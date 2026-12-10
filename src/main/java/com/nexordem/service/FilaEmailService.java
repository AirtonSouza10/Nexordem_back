package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.jsoup.Jsoup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.core.io.ByteArrayResource;

import com.nexordem.email.ContextoEmail;
import com.nexordem.email.MarcaEmail;
import com.nexordem.email.TemplateEmail;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.enumerator.StatusEmail;
import com.nexordem.repository.EmailMensagemRepository;

import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Fila de e-mails: grava as mensagens na mesma transacao do fato que as gerou e um agendador envia aos
 * poucos (limite por minuto), com novas tentativas espacadas quando o SMTP falha.
 */
@Service
public class FilaEmailService {

    private static final Logger log = LoggerFactory.getLogger(FilaEmailService.class);

    public record Anexo(String tipo, String valor) {
    }

    private final EmailMensagemRepository repository;
    private final JavaMailSender mailSender;
    private final MarcaEmail marca;
    private final QrCodeService qrCode;
    private final com.nexordem.repository.CertificadoRepository certificados;
    private final ArquivoService arquivos;
    private final ObjectMapper json;
    private final DescadastroService descadastro;
    private final TransactionTemplate tx;
    private final String remetente;
    private final int limitePorMinuto;
    private final int maxTentativas;

    public FilaEmailService(EmailMensagemRepository repository, JavaMailSender mailSender, QrCodeService qrCode,
            com.nexordem.repository.CertificadoRepository certificados, ArquivoService arquivos, ObjectMapper json, DescadastroService descadastro,
            MarcaEmail marca, PlatformTransactionManager transacoes,
            @Value("${api.email.remetente:Nexordem <nao-responda@nexordem.local>}") String remetente,
            @Value("${api.email.limite-por-minuto:30}") int limitePorMinuto,
            @Value("${api.email.max-tentativas:3}") int maxTentativas) {
        this.repository = repository;
        this.mailSender = mailSender;
        this.qrCode = qrCode;
        this.certificados = certificados;
        this.arquivos = arquivos;
        this.json = json;
        this.descadastro = descadastro;
        this.marca = marca;
        this.tx = new TransactionTemplate(transacoes);
        this.remetente = remetente;
        this.limitePorMinuto = Math.max(1, limitePorMinuto);
        this.maxTentativas = Math.max(1, maxTentativas);
    }

    /** Grava na fila. Com chave repetida, nao grava de novo (devolve false). */
    @Transactional
    public boolean enfileirar(EmailMensagem m, List<Anexo> anexos) {
        if (m.getChave() != null && repository.existsByChave(m.getChave())) {
            return false;
        }
        if (anexos != null && !anexos.isEmpty()) {
            m.setAnexos(json.writeValueAsString(anexos));
        }
        m.setStatus(StatusEmail.PENDENTE);
        m.setProximaTentativaEm(LocalDateTime.now());
        repository.save(m);
        return true;
    }

    /** Envia o que couber no limite do minuto. Chamado pelo agendador (e pelos testes). */
    public int processarFila() {
        List<Long> ids = tx.execute(s -> {
            LocalDateTime agora = LocalDateTime.now();
            repository.liberarPresas(agora.minusMinutes(10));
            long enviadosNoMinuto = repository.countByEnviadoEmAfter(agora.minusMinutes(1));
            int vagas = (int) Math.max(0, limitePorMinuto - enviadosNoMinuto);
            if (vagas == 0) {
                return List.<Long>of();
            }
            List<Long> lista = repository.proximosDaFila(agora, vagas);
            for (EmailMensagem m : repository.findAllById(lista)) {
                m.setStatus(StatusEmail.ENVIANDO);
            }
            return lista;
        });
        int enviados = 0;
        for (Long id : ids == null ? List.<Long>of() : ids) {
            if (enviar(id)) {
                enviados++;
            }
        }
        return enviados;
    }

    private boolean enviar(Long id) {
        EmailMensagem m = repository.findById(id).orElse(null);
        if (m == null) {
            return false;
        }
        String erro = null;
        try {
            mailSender.send(montar(m));
        } catch (Exception e) {
            erro = e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "" : e.getMessage());
            log.warn("Falha ao enviar e-mail {} (tentativa {}): {}", id, m.getTentativas() + 1, erro);
        }
        String falha = erro;
        tx.executeWithoutResult(s -> {
            EmailMensagem atual = repository.findById(id).orElseThrow();
            atual.setTentativas(atual.getTentativas() + 1);
            if (falha == null) {
                atual.setStatus(StatusEmail.ENVIADO);
                atual.setEnviadoEm(LocalDateTime.now());
                atual.setErro(null);
                marcarCertificadosEnviados(atual);
            } else {
                atual.setErro(falha.length() > 500 ? falha.substring(0, 500) : falha);
                if (atual.getTentativas() >= maxTentativas) {
                    atual.setStatus(StatusEmail.FALHA);
                } else {
                    atual.setStatus(StatusEmail.PENDENTE);
                    // espera crescente: 1, 5, 25 minutos...
                    atual.setProximaTentativaEm(LocalDateTime.now()
                            .plusMinutes((long) Math.pow(5, atual.getTentativas() - 1)));
                }
            }
        });
        return falha == null;
    }

    private MimeMessage montar(EmailMensagem m) throws Exception {
        Map<String, String> extras = m.getCabecalhos() == null ? Map.of()
                : json.readValue(m.getCabecalhos(), new TypeReference<Map<String, String>>() {
                });
        MimeMessage msg = criarMensagem(extras.get("Message-ID"));
        MimeMessageHelper h = new MimeMessageHelper(msg, true, "UTF-8");
        InternetAddress de = new InternetAddress(remetente);
        String endereco = m.getRemetenteEmail() == null || m.getRemetenteEmail().isBlank() ? de.getAddress()
                : m.getRemetenteEmail();
        String nome = m.getRemetenteNome() != null && !m.getRemetenteNome().isBlank() ? m.getRemetenteNome()
                : de.getPersonal();
        de = nome == null ? new InternetAddress(endereco) : new InternetAddress(endereco, nome, "UTF-8");
        h.setFrom(de);
        if (m.getResponderPara() != null && !m.getResponderPara().isBlank()) {
            h.setReplyTo(m.getResponderPara());
        }
        h.setTo(m.getNomeDestinatario() == null ? new InternetAddress(m.getDestinatario())
                : new InternetAddress(m.getDestinatario(), m.getNomeDestinatario(), "UTF-8"));
        h.setSubject(m.getAssunto());
        for (Map.Entry<String, String> c : extras.entrySet()) {
            if (!"Message-ID".equals(c.getKey())) {
                msg.setHeader(c.getKey(), c.getValue());
            }
        }
        String corpo = m.getCorpoHtml();
        if (corpo.contains(TemplateEmail.LINK_DESCADASTRO)) {
            String link = descadastro.link(m.getId());
            corpo = corpo.replace(TemplateEmail.LINK_DESCADASTRO, link);
            msg.setHeader("List-Unsubscribe", "<" + link + ">");
        }
        // logotipo anexado (Content-ID) em vez da URL, se configurado
        var logo = marca.paraAnexo(corpo);
        if (logo.isPresent()) {
            corpo = logo.get().corpo();
        }
        String texto = m.getFinalidade() == com.nexordem.enumerator.FinalidadeEmail.MAILING
                ? com.nexordem.mailing.email.TextoPlano.gerar(corpo)
                : Jsoup.parse(corpo).wholeText().replaceAll("\\n{3,}", "\n\n").trim();
        h.setText(texto, corpo);
        if (logo.isPresent()) {
            h.addInline(MarcaEmail.CID_LOGO, new ByteArrayResource(logo.get().png()), "image/png");
        }
        if (m.getAnexos() != null) {
            for (Anexo a : json.readValue(m.getAnexos(), new TypeReference<List<Anexo>>() {
            })) {
                if ("QRCODE".equals(a.tipo())) {
                    h.addInline(ContextoEmail.CID_QRCODE, new ByteArrayResource(qrCode.png(a.valor(), 360)),
                            "image/png");
                } else if ("CERTIFICADO".equals(a.tipo())) {
                    var c = certificados.findById(Long.valueOf(a.valor())).orElse(null);
                    if (c == null || c.getArquivo() == null) {
                        throw new IllegalStateException("Certificado " + a.valor() + " não encontrado");
                    }
                    byte[] pdf = arquivos.conteudo(arquivos.buscar(c.getArquivo().getId()));
                    h.addAttachment("certificado-" + c.getCodigoValidacao() + ".pdf", new ByteArrayResource(pdf),
                            "application/pdf");
                } else if ("ARQUIVO".equals(a.tipo())) {
                    var arq = arquivos.buscar(java.util.UUID.fromString(a.valor()));
                    h.addAttachment(arq.getNomeOriginal(), new ByteArrayResource(arquivos.conteudo(arq)),
                            arq.getContentType());
                }
            }
        }
        return msg;
    }

    /** Com Message-ID proprio, a mensagem nao deixa o JavaMail trocar o identificador ao salvar. */
    private MimeMessage criarMensagem(String messageId) {
        if (messageId == null || !(mailSender instanceof org.springframework.mail.javamail.JavaMailSenderImpl impl)) {
            return mailSender.createMimeMessage();
        }
        return new MimeMessage(impl.getSession()) {
            @Override
            protected void updateMessageID() throws jakarta.mail.MessagingException {
                setHeader("Message-ID", messageId);
            }
        };
    }

    private void marcarCertificadosEnviados(EmailMensagem m) {
        if (m.getAnexos() == null) {
            return;
        }
        for (Anexo a : json.readValue(m.getAnexos(), new TypeReference<List<Anexo>>() {
        })) {
            if ("CERTIFICADO".equals(a.tipo())) {
                certificados.findById(Long.valueOf(a.valor())).ifPresent(c -> c.setEnviadoPorEmailEm(LocalDateTime.now()));
            }
        }
    }

    /** Volta uma mensagem com falha (ou cancelada) para a fila. */
    @Transactional
    public void reenviar(EmailMensagem m) {
        if (m.getStatus() == StatusEmail.FALHA || m.getStatus() == StatusEmail.CANCELADO) {
            m.setStatus(StatusEmail.PENDENTE);
            m.setTentativas(0);
            m.setErro(null);
            m.setProximaTentativaEm(LocalDateTime.now());
            repository.save(m);
        }
    }
}

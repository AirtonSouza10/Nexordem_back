package com.nexordem.mailing.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.dto.PreviaEmailDTO;
import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.EmailEditorRequestDTO;
import com.nexordem.mailing.dto.EnvioTesteDTO;
import com.nexordem.mailing.dto.EnvioTesteRequestDTO;
import com.nexordem.mailing.dto.VerificacaoEmailDTO;
import com.nexordem.mailing.email.ChecagensEmail;
import com.nexordem.mailing.email.ContextoMailing;
import com.nexordem.variaveis.MotorVariaveis;
import com.nexordem.mailing.email.SanitizadorHtmlEmail;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.service.FilaEmailService;

import lombok.RequiredArgsConstructor;

/** Apoio ao editor: variaveis, pre-visualizacao com dados de um contato, checagens e envio de teste. */
@Service
@RequiredArgsConstructor
public class EditorEmailService {

    public static final int MAX_EMAILS_TESTE = 5;
    static final String PREFIXO_TESTE = "[Teste] ";

    private final MailingAcessoService acesso;
    private final ContextoMailing contexto;
    private final ContatoRepository contatos;
    private final UnidadeRepository unidades;
    private final FilaEmailService fila;

    @Transactional(readOnly = true)
    public List<VariavelEmailDTO> variaveis(Long unidadeId) {
        acesso.exigir(unidadeId);
        return contexto.variaveis(unidadeId);
    }

    @Transactional(readOnly = true)
    public PreviaEmailDTO previa(EmailEditorRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        ContextoMailing.Contexto ctx = contexto(dto.unidadeId(), dto.contatoId());
        String html = renderizar(dto.html(), dto.preHeader(), ctx);
        return new PreviaEmailDTO(MotorVariaveis.texto(dto.assunto(), ctx.valores()), html, ctx.dadosDe());
    }

    @Transactional(readOnly = true)
    public VerificacaoEmailDTO verificar(EmailEditorRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        return ChecagensEmail.verificar(dto.assunto(), SanitizadorHtmlEmail.limpar(dto.html()),
                contexto.conhecidas(dto.unidadeId()));
    }

    @Transactional
    public EnvioTesteDTO enviarTeste(EnvioTesteRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        Set<String> emails = new LinkedHashSet<>();
        List<String> invalidos = new ArrayList<>();
        for (String e : dto.emails()) {
            String n = EmailsMailing.normalizar(e);
            if (n == null || n.isEmpty()) {
                continue;
            }
            if (EmailsMailing.valido(n)) {
                emails.add(n);
            } else {
                invalidos.add(e.trim());
            }
        }
        if (!invalidos.isEmpty()) {
            throw new NegocioException("EMAIL_INVALIDO", "E-mail inválido: " + String.join(", ", invalidos) + ".");
        }
        if (emails.isEmpty()) {
            throw new NegocioException("SEM_DESTINATARIO", "Informe ao menos um e-mail para o teste.");
        }
        if (emails.size() > MAX_EMAILS_TESTE) {
            throw new NegocioException("TESTE_LIMITE", "O teste vai para no máximo " + MAX_EMAILS_TESTE + " e-mails.");
        }
        if (dto.assunto() == null || dto.assunto().isBlank()) {
            throw new NegocioException("ASSUNTO_VAZIO", "Preencha o assunto antes de testar.");
        }
        String limpo = SanitizadorHtmlEmail.limpar(dto.html());
        VerificacaoEmailDTO verificacao = ChecagensEmail.verificar(dto.assunto(), limpo,
                contexto.conhecidas(dto.unidadeId()));
        ContextoMailing.Contexto ctx = contexto(dto.unidadeId(), dto.contatoId());
        String corpo = renderizar(limpo, dto.preHeader(), ctx);
        String assunto = PREFIXO_TESTE + MotorVariaveis.texto(dto.assunto(), ctx.valores());
        if (assunto.length() > 250) {
            assunto = assunto.substring(0, 250);
        }
        for (String email : emails) {
            EmailMensagem m = new EmailMensagem();
            m.setFinalidade(FinalidadeEmail.MAILING);
            m.setUnidadeId(dto.unidadeId());
            m.setDestinatario(email);
            m.setAssunto(assunto);
            m.setCorpoHtml(corpo);
            fila.enfileirar(m, List.of());
        }
        return new EnvioTesteDTO(List.copyOf(emails), verificacao);
    }

    private ContextoMailing.Contexto contexto(Long unidadeId, Long contatoId) {
        String nome = unidades.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId)).getNome();
        if (contatoId == null) {
            return contexto.ficticio(unidadeId, nome);
        }
        Contato c = contatos.findById(contatoId).filter(x -> x.getUnidadeId().equals(unidadeId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contato", contatoId));
        return contexto.doContato(c, nome, null);
    }

    /** Limpa o HTML, preenche as variaveis e coloca o pre-header (texto escondido que aparece na caixa de entrada). */
    static String renderizar(String html, String preHeader, ContextoMailing.Contexto ctx) {
        String preenchido = MotorVariaveis.html(SanitizadorHtmlEmail.limpar(html), ctx.valores(), ctx.brutos());
        return inserirPreHeader(preenchido, MotorVariaveis.texto(preHeader, ctx.valores()));
    }

    public static String inserirPreHeader(String html, String preHeader) {
        if (preHeader == null || preHeader.isBlank()) {
            return html;
        }
        String div = "<div style=\"display:none;font-size:1px;color:#ffffff;line-height:1px;max-height:0px;"
                + "max-width:0px;opacity:0;overflow:hidden;mso-hide:all;\">" + HtmlUtils.htmlEscape(preHeader, "UTF-8")
                // espacos invisiveis evitam que o inicio do texto do e-mail apareca depois do pre-header
                + "&#847;&zwnj;&nbsp;".repeat(40) + "</div>";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)<body[^>]*>").matcher(html);
        if (m.find()) {
            return html.substring(0, m.end()) + div + html.substring(m.end());
        }
        return div + html;
    }
}

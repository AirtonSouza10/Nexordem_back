package com.nexordem.email;

import java.time.LocalDate;
import java.time.ZoneId;
import com.nexordem.variaveis.CatalogoVariaveis;
import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.Formatadores;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.Pessoa;
import com.nexordem.enumerator.ModalidadeEvento;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.service.QrCodeService;
import com.nexordem.utils.CpfUtils;

import lombok.RequiredArgsConstructor;

/** Monta os valores das variaveis dos e-mails a partir de uma inscricao (ou dados ficticios para a previa). */
@Component
@RequiredArgsConstructor
public class ContextoEmail {

    public static final Locale PT_BR = Locale.of("pt", "BR");
    private static final DateTimeFormatter EXTENSO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", PT_BR);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", PT_BR);
    /** Imagem embutida na mensagem (Content-ID). */
    public static final String CID_QRCODE = "qrcode";

    /** marca: logotipo e nome da unidade organizadora (cabecalho e rodape). */
    public record Contexto(Map<String, String> valores, Map<String, String> brutos, MarcaEmail.Marca marca) {
    }

    private final QrCodeService qrCode;
    private final InscricaoEventoRepository inscricoes;
    private final MarcaEmail marcas;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    @Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    private String absoluta(String caminho) {
        return (apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl) + caminho;
    }

    /**
     * @param paraEnvio true: QR code como imagem embutida (cid); false (previa na tela): imagem em base64.
     */
    public Contexto daInscricao(InscricaoEvento i, boolean paraEnvio) {
        Evento e = i.getEvento();
        Pessoa p = i.getPessoa();
        Map<String, String> v = new LinkedHashMap<>();
        v.put("participante.nome", p.getNomeCompleto());
        v.put("participante.primeiroNome", primeiroNome(p.getNomeCompleto()));
        v.put("participante.cpf", p.getCpf() == null ? "" : CpfUtils.mascarar(p.getCpf()));
        v.put("participante.oab", p.getOabNumero() == null ? "" : p.getOabNumero() + "/" + p.getOabUf());
        v.put("participante.email", p.getEmail());
        evento(v, e);
        v.put("inscricao.codigo", i.getCodigo());
        v.put("inscricao.situacao", situacao(i.getStatus()));
        v.put("inscricao.categoria", i.getCategoria().getNome());
        v.put("inscricao.valor", valor(i));
        v.put("inscricao.motivo", i.getMotivoCancelamento() == null ? "" : i.getMotivoCancelamento());
        v.put("inscricao.linkConsulta", frontUrl + "/minha-inscricao?codigo=" + i.getCodigo());
        Map<String, String> brutos = new LinkedHashMap<>();
        brutos.put("inscricao.qrcode", qrcode(i.getCodigo(), paraEnvio));
        brutos.put("inscricao.orientacao", orientacao(i));
        return contexto(v, brutos, e);
    }

    /** E-mail de envio de certificado (participante ou equipe, que nao tem inscricao). */
    public Contexto doCertificado(com.nexordem.entidade.Certificado c, String urlValidacao) {
        Evento e = c.getEvento();
        Pessoa p = c.getPessoa();
        Map<String, String> v = new LinkedHashMap<>();
        v.put("participante.nome", c.getNomeImpresso());
        v.put("participante.primeiroNome", primeiroNome(c.getNomeImpresso()));
        v.put("participante.cpf", p.getCpf() == null ? "" : CpfUtils.mascarar(p.getCpf()));
        v.put("participante.oab", p.getOabNumero() == null ? "" : p.getOabNumero() + "/" + p.getOabUf());
        v.put("participante.email", p.getEmail());
        evento(v, e);
        InscricaoEvento i = c.getInscricao();
        v.put("inscricao.codigo", i == null ? "" : i.getCodigo());
        v.put("inscricao.linkConsulta", i == null ? "" : frontUrl + "/minha-inscricao?codigo=" + i.getCodigo());
        v.put("certificado.codigo", c.getCodigoValidacao());
        v.put("certificado.urlValidacao", urlValidacao);
        v.put("certificado.documento", c.getPosseComissaoNome() != null ? "termo de posse" : "certificado");
        Map<String, String> brutos = new LinkedHashMap<>();
        brutos.put("inscricao.qrcode", "");
        brutos.put("inscricao.orientacao", "");
        return contexto(v, brutos, e);
    }

    /** Integrante da equipe (sem inscricao): as variaveis da inscricao ficam vazias. */
    public Contexto daPessoa(Pessoa p, Evento e) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("participante.nome", p.getNomeCompleto());
        v.put("participante.primeiroNome", primeiroNome(p.getNomeCompleto()));
        v.put("participante.cpf", p.getCpf() == null ? "" : CpfUtils.mascarar(p.getCpf()));
        v.put("participante.oab", p.getOabNumero() == null ? "" : p.getOabNumero() + "/" + p.getOabUf());
        v.put("participante.email", p.getEmail());
        evento(v, e);
        for (String k : new String[] { "inscricao.codigo", "inscricao.situacao", "inscricao.categoria",
                "inscricao.valor", "inscricao.motivo", "inscricao.linkConsulta" }) {
            v.put(k, "");
        }
        Map<String, String> brutos = new LinkedHashMap<>();
        brutos.put("inscricao.qrcode", "");
        brutos.put("inscricao.orientacao", "");
        return contexto(v, brutos, e);
    }

    private Contexto contexto(Map<String, String> v, Map<String, String> brutos, Evento e) {
        MarcaEmail.Marca marca = marcas.daUnidade(e.getUnidade().getId(), e.getUnidade().getNome());
        brutos.put("unidade.logo", marca.img());
        v.put("unidade.logoUrl", marca.logoUrl() == null ? "" : marca.logoUrl());
        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        v.put("data.hoje", hoje.format(EXTENSO));
        v.put("data.hoje" + Formatadores.BRUTO, hoje.toString());
        v.putIfAbsent("certificado.documento", "certificado");
        return new Contexto(v, brutos, marca);
    }

    /**
     * Dados de exemplo das variaveis, para pre-visualizar um modelo sem inscricao real. Logotipo real da unidade
     * (nula = o geral do cliente).
     */
    public Contexto ficticio(Long unidadeId, String unidadeNome) {
        Map<String, String> v = new LinkedHashMap<>();
        v.putAll(CatalogoVariaveis.exemplos(ContextoVariaveis.EVENTO_INSCRICAO));
        Map<String, String> brutos = new LinkedHashMap<>();
        brutos.put("inscricao.qrcode", qrcode("EVT-7K3P9Q", false));
        brutos.put("inscricao.orientacao", "<p>Sua inscrição está confirmada. Guarde o QR code para a entrada.</p>");
        String nome = unidadeNome == null ? "Subseção de Ceilândia" : unidadeNome;
        v.put("unidade.nome", nome);
        MarcaEmail.Marca marca = marcas.daUnidade(unidadeId, nome);
        brutos.put("unidade.logo", marca.img());
        v.put("unidade.logoUrl", marca.logoUrl() == null ? "" : marca.logoUrl());
        return new Contexto(v, brutos, marca);
    }

    /** Participante e inscricao de exemplo com os dados reais do evento (previa sem inscricao). */
    public Contexto ficticioDoEvento(Evento e) {
        Contexto base = ficticio(e.getUnidade().getId(), e.getUnidade().getNome());
        Map<String, String> v = new LinkedHashMap<>(base.valores());
        evento(v, e);
        Map<String, String> brutos = new LinkedHashMap<>(base.brutos());
        return contexto(v, brutos, e);
    }

    private void evento(Map<String, String> v, Evento e) {
        v.put("evento.titulo", e.getTitulo());
        v.put("evento.dataInicio", e.getDataInicio().format(EXTENSO));
        // valores de origem para as formatacoes ({{evento.dataInicio | data:"dd/MM"}}, {{evento.cargaHoraria | horas}})
        v.put("evento.dataInicio" + Formatadores.BRUTO, e.getDataInicio().toString());
        v.put("evento.horaInicio" + Formatadores.BRUTO, e.getDataInicio().toString());
        v.put("evento.dataFim" + Formatadores.BRUTO, e.getDataFim().toString());
        v.put("evento.horaFim" + Formatadores.BRUTO, e.getDataFim().toString());
        v.put("evento.cargaHoraria" + Formatadores.BRUTO, String.valueOf(e.getCargaHorariaTotal()));
        v.put("evento.horaInicio", e.getDataInicio().format(HORA));
        v.put("evento.dataFim", e.getDataFim().format(EXTENSO));
        v.put("evento.horaFim", e.getDataFim().format(HORA));
        String local = e.getLocal();
        if ((local == null || local.isBlank()) && e.getModalidade() == ModalidadeEvento.ONLINE) {
            local = "Online";
        }
        v.put("evento.local", local == null ? "" : local);
        v.put("evento.endereco", e.getEndereco() == null ? "" : e.getEndereco());
        v.put("evento.linkTransmissao", e.getLinkTransmissao() == null ? "" : e.getLinkTransmissao());
        v.put("evento.cargaHoraria", cargaHoraria(e.getCargaHorariaTotal()));
        v.put("evento.link", frontUrl + "/agenda/" + e.getSlug());
        String banner = com.nexordem.service.ArquivoService.urlPublica(e.getBanner());
        v.put("evento.bannerUrl", banner == null ? "" : absoluta(banner));
        v.put("evento.linkAgenda", absoluta("/api/v1/publico/eventos/" + e.getSlug() + "/agenda.ics"));
        v.put("evento.instrucoesPagamento", e.getInstrucoesPagamento() == null ? "" : e.getInstrucoesPagamento());
        v.put("unidade.nome", e.getUnidade().getNome());
        v.put("comissao.nome", e.getComissao() == null ? "" : e.getComissao().getNome());
    }

    /** Proximo passo do participante, em HTML (os textos de fora sao escapados). */
    private String orientacao(InscricaoEvento i) {
        return switch (i.getStatus()) {
            case PENDENTE_PAGAMENTO -> {
                String instrucoes = i.getEvento().getInstrucoesPagamento();
                StringBuilder sb = new StringBuilder("<p><strong>Valor a pagar:</strong> ")
                        .append(HtmlUtils.htmlEscape(valor(i))).append("</p>");
                if (instrucoes != null && !instrucoes.isBlank()) {
                    sb.append("<p><strong>Como pagar:</strong><br>")
                            .append(HtmlUtils.htmlEscape(instrucoes).replace("\n", "<br>")).append("</p>");
                }
                yield sb.append("<p>Depois de pagar, envie o comprovante em \"Minha inscrição\". A equipe confere e")
                        .append(" confirma a sua vaga.</p>").toString();
            }
            case PENDENTE_APROVACAO -> "<p>A equipe vai conferir o comprovante da sua categoria. Se ainda não"
                    + " enviou, envie em \"Minha inscrição\".</p>";
            case LISTA_ESPERA -> "<p>As vagas estão ocupadas e você está na lista de espera (posição "
                    + posicaoNaLista(i) + "). Avisaremos por e-mail se uma vaga abrir.</p>";
            case CONFIRMADA -> "<p>Sua inscrição está confirmada. Guarde o QR code para a entrada.</p>";
            case CANCELADA, RECUSADA -> "";
        };
    }

    private int posicaoNaLista(InscricaoEvento i) {
        return (int) inscricoes.listarPorStatus(i.getEvento().getId(), Set.of(StatusInscricao.LISTA_ESPERA)).stream()
                .filter(o -> o.getDataInscricao().isBefore(i.getDataInscricao())
                        || (o.getDataInscricao().isEqual(i.getDataInscricao()) && o.getId() < i.getId()))
                .count() + 1;
    }

    private String qrcode(String codigo, boolean paraEnvio) {
        String src = paraEnvio ? "cid:" + CID_QRCODE
                : "data:image/png;base64," + Base64.getEncoder().encodeToString(qrCode.png(codigo, 220));
        return "<img src=\"" + src + "\" width=\"180\" height=\"180\" alt=\"QR code da inscrição "
                + HtmlUtils.htmlEscape(codigo) + "\">";
    }

    public static String situacao(StatusInscricao s) {
        return switch (s) {
            case PENDENTE_PAGAMENTO -> "Aguardando pagamento";
            case PENDENTE_APROVACAO -> "Aguardando conferência do comprovante";
            case CONFIRMADA -> "Confirmada";
            case LISTA_ESPERA -> "Lista de espera";
            case CANCELADA -> "Cancelada";
            case RECUSADA -> "Recusada";
        };
    }

    private static String valor(InscricaoEvento i) {
        if (i.isIsento()) {
            return "Isento";
        }
        BigDecimal v = i.getValorFinal();
        return v == null || v.signum() == 0 ? "Gratuito" : NumberFormat.getCurrencyInstance(PT_BR).format(v);
    }

    static String primeiroNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return "";
        }
        return nome.trim().split("\\s+")[0];
    }

    /** 480 -> "8 horas"; 90 -> "1 hora e 30 minutos". */
    public static String cargaHoraria(int minutos) {
        int h = minutos / 60;
        int m = minutos % 60;
        String horas = h == 1 ? "1 hora" : h + " horas";
        if (m == 0) {
            return h == 0 ? "" : horas;
        }
        String min = m + (m == 1 ? " minuto" : " minutos");
        return h == 0 ? min : horas + " e " + min;
    }

    /** Usado em testes e na previa: data por extenso. */
    public static String extenso(LocalDateTime d) {
        return d.format(EXTENSO);
    }
}

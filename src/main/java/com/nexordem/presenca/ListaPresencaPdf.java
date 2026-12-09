package com.nexordem.presenca;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Collator;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.nexordem.entidade.Evento;
import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.entidade.SessaoEvento;
import com.nexordem.utils.CpfUtils;
import com.nexordem.logotipo.LogotiposImpressao;
import com.nexordem.pdf.FontesPdf;
import com.openhtmltopdf.outputdevice.helper.ExternalResourceControlPriority;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

import lombok.RequiredArgsConstructor;

/**
 * Lista de presenca em PDF (A4 retrato) para colher assinaturas na porta do evento. No cabecalho, o logotipo da
 * unidade em versao para impressao em preto (monocromatico do cliente; sem ele, o principal; sem logo do cliente, o
 * Nexordem monocromatico).
 */
@Component
@RequiredArgsConstructor
public class ListaPresencaPdf {

    private final LogotiposImpressao logotipos;

    public record Arquivo(String nome, byte[] conteudo) {
    }

    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", PT_BR);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter GERADO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public Arquivo gerar(Evento evento, SessaoEvento sessao, List<InscricaoEvento> inscricoes) {
        Collator collator = Collator.getInstance(PT_BR);
        collator.setStrength(Collator.PRIMARY);
        List<InscricaoEvento> ordenadas = inscricoes.stream()
                .sorted(Comparator.comparing((InscricaoEvento i) -> i.getPessoa().getNomeCompleto(), collator))
                .toList();

        LogotiposImpressao.Imagem logo = logotipos.da(evento.getUnidade().getId()).paraImpressaoMonocromatica();
        String html = html(evento, sessao, ordenadas, logo);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder b = new PdfRendererBuilder();
            b.useFastMode();
            FontesPdf.registrar(b);
            // so imagens embutidas (o logotipo); nada de fora
            b.useExternalResourceAccessControl((uri, tipo) -> uri != null && uri.startsWith("data:"),
                    ExternalResourceControlPriority.RUN_BEFORE_RESOLVING_URI);
            b.withHtmlContent(html, null);
            b.toStream(out);
            b.run();
            return new Arquivo(nomeArquivo(evento, sessao), out.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String html(Evento evento, SessaoEvento sessao, List<InscricaoEvento> inscricoes,
            LogotiposImpressao.Imagem logo) {
        LocalDateTime inicio = sessao != null ? sessao.getInicio() : evento.getDataInicio();
        LocalDateTime fim = sessao != null ? sessao.getFim() : evento.getDataFim();
        String local = sessao != null && sessao.getLocal() != null ? sessao.getLocal() : evento.getLocal();
        String quando = DATA.format(inicio) + ", " + HORA.format(inicio) + " às "
                + (fim.toLocalDate().equals(inicio.toLocalDate()) ? HORA.format(fim)
                        : DATA.format(fim) + ", " + HORA.format(fim));

        StringBuilder linhas = new StringBuilder();
        int n = 1;
        for (InscricaoEvento i : inscricoes) {
            linhas.append("<tr><td class=\"num\">").append(n++).append("</td><td>")
                    .append(esc(i.getPessoa().getNomeCompleto())).append("<div class=\"sub\">")
                    .append(esc(i.getCategoria().getNome())).append(" · ").append(esc(i.getCodigo()))
                    .append("</div></td><td class=\"cpf\">").append(esc(CpfUtils.mascarar(i.getPessoa().getCpf())))
                    .append("</td><td class=\"ass\"></td></tr>");
        }
        if (inscricoes.isEmpty()) {
            linhas.append("<tr><td colspan=\"4\" class=\"vazio\">Nenhuma inscrição confirmada.</td></tr>");
        }

        return """
                <!DOCTYPE html>
                <html><head><meta charset="UTF-8"/><style>
                @page { size: A4 portrait; margin: 16mm 12mm 18mm 12mm;
                  @bottom-left { content: "Gerada em %s via Nexordem"; font-family: Inter, sans-serif; font-size: 7.5pt; color: #555; }
                  @bottom-right { content: "Página " counter(page) " de " counter(pages); font-family: Inter, sans-serif; font-size: 7.5pt; color: #555; } }
                body { font-family: Inter, sans-serif; font-size: 9.5pt; color: #111; }
                .cabecalho { width: 100%%; border-collapse: collapse; margin-bottom: 3mm; border-bottom: 0.4mm solid #111; }
                .cabecalho td { border: 0; padding: 0 0 3mm 0; height: auto; vertical-align: middle; }
                .cabecalho .logo { width: 52mm; padding-right: 5mm; }
                .cabecalho .logo img { max-width: 50mm; max-height: 16mm; }
                .unidade { font-size: 8.5pt; color: #444; text-transform: uppercase; letter-spacing: 1px; }
                h1 { font-size: 15pt; font-weight: 700; margin: 1mm 0 1mm; }
                h2 { font-size: 11pt; margin: 0 0 1mm; font-weight: normal; }
                .info { font-size: 9pt; color: #333; margin-bottom: 4mm; }
                table { width: 100%%; border-collapse: collapse; -fs-table-paginate: paginate; }
                thead { display: table-header-group; }
                th { background: #eee; font-weight: 600; font-size: 8.5pt; text-align: left; padding: 2mm; border: 0.3mm solid #999; }
                td { padding: 1.5mm 2mm; border: 0.3mm solid #999; vertical-align: middle; height: 9mm; }
                tr { page-break-inside: avoid; }
                .num { width: 8mm; text-align: right; color: #555; }
                .cpf { width: 32mm; white-space: nowrap; }
                .ass { width: 62mm; }
                .sub { font-size: 7.5pt; color: #666; }
                .vazio { text-align: center; color: #666; height: 14mm; }
                .total { margin-top: 3mm; font-size: 9pt; color: #333; }
                </style></head><body>
                <table class="cabecalho"><tr><td class="logo">%s</td><td>
                <div class="unidade">%s</div>
                <h1>%s</h1>
                <h2>Lista de presença%s</h2>
                <div class="info">%s%s</div>
                </td></tr></table>
                <table><thead><tr><th class="num">Nº</th><th>Participante</th><th class="cpf">CPF</th>
                <th class="ass">Assinatura</th></tr></thead><tbody>%s</tbody></table>
                <div class="total">%d inscrição(ões) confirmada(s).</div>
                </body></html>
                """.formatted(GERADO.format(LocalDateTime.now()), logo == null ? "" : logo.tag("logo-unidade"),
                esc(evento.getUnidade().getNome()),
                esc(evento.getTitulo()), sessao == null ? "" : ": " + esc(sessao.getTitulo()), esc(quando),
                local == null || local.isBlank() ? "" : " · " + esc(local), linhas, inscricoes.size());
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String nomeArquivo(Evento evento, SessaoEvento sessao) {
        String base = "lista-presenca-" + (evento.getSlug() == null ? evento.getId() : evento.getSlug())
                + (sessao == null ? "" : "-sessao-" + sessao.getOrdem());
        return base.replaceAll("[^a-zA-Z0-9-]", "") + ".pdf";
    }
}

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
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

/** Lista de presenca em PDF (A4 retrato) para colher assinaturas na porta do evento. */
@Component
public class ListaPresencaPdf {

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

        String html = html(evento, sessao, ordenadas);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder b = new PdfRendererBuilder();
            b.useFastMode();
            b.withHtmlContent(html, null);
            b.toStream(out);
            b.run();
            return new Arquivo(nomeArquivo(evento, sessao), out.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String html(Evento evento, SessaoEvento sessao, List<InscricaoEvento> inscricoes) {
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
                  @bottom-left { content: "Gerada em %s"; font-family: Helvetica, sans-serif; font-size: 8pt; color: #666; }
                  @bottom-right { content: "Página " counter(page) " de " counter(pages); font-family: Helvetica, sans-serif; font-size: 8pt; color: #666; } }
                body { font-family: Helvetica, sans-serif; font-size: 10pt; color: #111; }
                .unidade { font-size: 9pt; color: #555; text-transform: uppercase; letter-spacing: 1px; }
                h1 { font-size: 15pt; margin: 2mm 0 1mm; }
                h2 { font-size: 11pt; margin: 0 0 1mm; font-weight: normal; }
                .info { font-size: 9pt; color: #333; margin-bottom: 4mm; }
                table { width: 100%%; border-collapse: collapse; -fs-table-paginate: paginate; }
                thead { display: table-header-group; }
                th { background: #eee; font-size: 8.5pt; text-align: left; padding: 2mm; border: 0.3mm solid #999; }
                td { padding: 1.5mm 2mm; border: 0.3mm solid #999; vertical-align: middle; height: 9mm; }
                tr { page-break-inside: avoid; }
                .num { width: 8mm; text-align: right; color: #555; }
                .cpf { width: 32mm; white-space: nowrap; }
                .ass { width: 62mm; }
                .sub { font-size: 7.5pt; color: #666; }
                .vazio { text-align: center; color: #666; height: 14mm; }
                .total { margin-top: 3mm; font-size: 9pt; color: #333; }
                </style></head><body>
                <div class="unidade">%s</div>
                <h1>%s</h1>
                <h2>Lista de presença%s</h2>
                <div class="info">%s%s</div>
                <table><thead><tr><th class="num">Nº</th><th>Participante</th><th class="cpf">CPF</th>
                <th class="ass">Assinatura</th></tr></thead><tbody>%s</tbody></table>
                <div class="total">%d inscrição(ões) confirmada(s).</div>
                </body></html>
                """.formatted(GERADO.format(LocalDateTime.now()), esc(evento.getUnidade().getNome()),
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

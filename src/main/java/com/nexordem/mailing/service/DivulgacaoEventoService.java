package com.nexordem.mailing.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.entidade.Evento;
import com.nexordem.enumerator.ModalidadeEvento;
import com.nexordem.enumerator.StatusEvento;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.CampanhaDTO;
import com.nexordem.mailing.dto.CampanhaRequestDTO;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.enumerator.TipoDestinatario;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.repository.EventoRepository;
import com.nexordem.service.ArquivoService;

/**
 * "Divulgar evento": cria um rascunho de campanha com o template de convite ja preenchido com os dados do
 * evento (nome, data, local, resumo, banner e o link da pagina publica). Os destinatarios ficam para a equipe.
 */
@Service
public class DivulgacaoEventoService {

    static final String TEMPLATE = "convite-evento";
    private static final Locale PT = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", PT);
    private static final int RESUMO = 320;

    private final EventoRepository eventos;
    private final TemplateMailingRepository templates;
    private final CampanhaMailingService campanhas;
    private final MailingAcessoService acesso;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    @Value("${api.publica.url:http://localhost:8080}")
    private String apiUrl;

    public DivulgacaoEventoService(EventoRepository eventos, TemplateMailingRepository templates,
            CampanhaMailingService campanhas, MailingAcessoService acesso) {
        this.eventos = eventos;
        this.templates = templates;
        this.campanhas = campanhas;
        this.acesso = acesso;
    }

    @Transactional
    public CampanhaDTO divulgar(Long eventoId) {
        Evento ev = eventos.findById(eventoId).orElseThrow(() -> new RecursoNaoEncontradoException("Evento", eventoId));
        Long unidadeId = ev.getUnidade().getId();
        acesso.exigir(unidadeId);
        if (ev.getStatus() == StatusEvento.RASCUNHO || ev.getStatus().isEncerrado() || !ev.isPublico()) {
            throw new NegocioException("EVENTO_NAO_DIVULGAVEL",
                    "Só dá para divulgar um evento publicado, ainda não encerrado e visível na agenda pública.");
        }
        TemplateMailing t = templates.findByChave(TEMPLATE)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Template", TEMPLATE));
        String nome = limitar("Divulgação: " + ev.getTitulo(), 150);
        String assunto = limitar("Convite: " + ev.getTitulo(), 250);
        String preHeader = limitar(quando(ev.getDataInicio()) + " · " + onde(ev).replace("<br>", ", "), 250);
        CampanhaDTO c = campanhas.criar(new CampanhaRequestDTO(unidadeId, nome, assunto, Jsoup.parse(preHeader).text(),
                null, null, null, TipoDestinatario.CATEGORIAS, List.of(), List.of(), null, null, false, false,
                t.getId()));
        return campanhas.conteudoGerado(c.id(), preencher(t.getMjml(), ev), preencher(t.getHtmlCompilado(), ev));
    }

    /** Troca os textos de exemplo do template de convite pelos dados do evento. */
    String preencher(String s, Evento ev) {
        if (s == null) {
            return null;
        }
        String link = frontUrl + "/agenda/" + ev.getSlug();
        String r = s.replace("Nome do evento ou da palestra", esc(ev.getTitulo()))
                .replace("12 de dezembro, às 14h", esc(quando(ev.getDataInicio())))
                .replace("Auditório da Subseção<br>Endereço completo", onde(ev))
                .replace("Descreva em poucas linhas o tema, quem vai falar e por que vale a pena participar.",
                        esc(resumo(ev)))
                .replace("href=\"https://\"", "href=\"" + esc(link) + "\"")
                .replace("Vagas limitadas. Evento gratuito, com certificado.", esc(rodape(ev)))
                .replace("Convite para o evento", esc(ev.getTitulo()));
        String banner = ArquivoService.urlPublica(ev.getBanner());
        if (banner != null) {
            String base = apiUrl.endsWith("/") ? apiUrl.substring(0, apiUrl.length() - 1) : apiUrl;
            r = r.replaceAll("[^\"']*imagens/evento\\.jpg", java.util.regex.Matcher.quoteReplacement(base + banner));
        }
        return r;
    }

    static String quando(LocalDateTime d) {
        String dia = d.format(DIA);
        String hora = d.getMinute() == 0 ? d.getHour() + "h" : d.getHour() + "h" + String.format("%02d", d.getMinute());
        return dia + ", às " + hora;
    }

    /** Local em HTML (ja escapado), com quebra de linha antes do endereco. */
    static String onde(Evento ev) {
        if (ev.getModalidade() == ModalidadeEvento.ONLINE) {
            return "Online · o link chega com a confirmação da inscrição";
        }
        String local = ev.getLocal() == null || ev.getLocal().isBlank() ? "Local a confirmar" : esc(ev.getLocal());
        String end = ev.getEndereco() == null || ev.getEndereco().isBlank() ? "" : "<br>" + esc(ev.getEndereco());
        String hibrido = ev.getModalidade() == ModalidadeEvento.HIBRIDO ? "<br>Também com transmissão online" : "";
        return local + end + hibrido;
    }

    static String resumo(Evento ev) {
        String texto = ev.getDescricao() == null ? "" : Jsoup.parse(ev.getDescricao()).text().trim();
        if (texto.isEmpty()) {
            return "Veja a programação completa e garanta a sua vaga na página do evento.";
        }
        if (texto.length() <= RESUMO) {
            return texto;
        }
        int corte = texto.lastIndexOf(' ', RESUMO);
        return texto.substring(0, corte > 0 ? corte : RESUMO) + "…";
    }

    static String rodape(Evento ev) {
        StringBuilder sb = new StringBuilder(ev.isGratuito() ? "Evento gratuito" : "Inscrições pela página do evento");
        if (ev.getCapacidade() != null) {
            sb.append(" · vagas limitadas");
        }
        if (ev.getCargaHorariaTotal() > 0) {
            sb.append(" · certificado de ").append(ev.getCargaHorariaTotal()).append("h para quem participar");
        }
        return sb.append('.').toString();
    }

    private static String esc(String s) {
        return HtmlUtils.htmlEscape(s == null ? "" : s, "UTF-8");
    }

    private static String limitar(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}

package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.RelatorioMigracaoEmailDTO;
import com.nexordem.dto.RelatorioMigracaoEmailDTO.Acao;
import com.nexordem.dto.RelatorioMigracaoEmailDTO.Item;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.ResolvedorTemplateEmail;
import com.nexordem.email.ResolvedorTemplateEmail.Resolucao;
import com.nexordem.entidade.ModeloEmail;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.mailing.entidade.TemplateMailing;
import com.nexordem.mailing.enumerator.CategoriaTemplate;
import com.nexordem.mailing.enumerator.EscopoTemplate;
import com.nexordem.mailing.enumerator.ModoEdicao;
import com.nexordem.mailing.repository.TemplateMailingRepository;
import com.nexordem.mailing.service.TemplatesEventoFabrica;
import com.nexordem.repository.ModeloEmailRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.VariavelRegistry;

import lombok.RequiredArgsConstructor;

/**
 * Migra os modelos antigos de e-mail ({@link ModeloEmail}) para os templates do editor ({@link TemplateMailing}),
 * sem mudar o que cada evento recebe:
 * <ul>
 * <li>o modelo que hoje e escolhido para uma unidade (ou para o sistema) vira o padrao dela em cada e-mail do
 * evento que ele cobre (um modelo antigo de "inscricao recebida", por exemplo, serve a tres e-mails novos);</li>
 * <li>os outros modelos (inativos ou mais antigos) viram templates comuns, para consulta e reuso;</li>
 * <li>os modelos do sistema que nunca foram editados ja foram substituidos pelos templates de fabrica;</li>
 * <li>comunicados e personalizados viram templates de divulgacao (base das campanhas do evento).</li>
 * </ul>
 * O modelo antigo fica guardado, marcado como migrado, e sai da escolha dos envios. Rodar de novo nao duplica
 * nada. A simulacao mostra o relatorio sem gravar.
 */
@Service
@RequiredArgsConstructor
public class MigracaoModelosEmailService {

    private static final Logger log = LoggerFactory.getLogger(MigracaoModelosEmailService.class);
    private static final String ENTIDADE = "MigracaoModeloEmail";

    private final ModeloEmailRepository modelos;
    private final TemplateMailingRepository templates;
    private final ResolvedorTemplateEmail resolvedor;
    private final ContextoEmail contexto;
    private final VariavelRegistry variaveis;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public RelatorioMigracaoEmailDTO simular() {
        exigirAdmin();
        return processar(false);
    }

    @Transactional
    public RelatorioMigracaoEmailDTO executar() {
        exigirAdmin();
        RelatorioMigracaoEmailDTO r = processar(true);
        auditoria.registrar(ENTIDADE, null, AcaoAuditoria.CRIACAO, null,
                Map.of("migrados", r.migrados(), "substituidosPelaFabrica", r.substituidosPelaFabrica(),
                        "comDiferencas", r.comDiferencas()));
        return r;
    }

    private void exigirAdmin() {
        if (!escopo.isSuperAdmin()) {
            throw new AcessoNegadoException("Só o administrador geral migra os modelos de e-mail.");
        }
    }

    // ------------------------------------------------------------------ processamento

    RelatorioMigracaoEmailDTO processar(boolean gravar) {
        List<ModeloEmail> todos = modelos.paraMigrar(escopo.exigirEmpresaId());
        Map<String, Long> escolhidos = escolhidos(todos);
        // padroes ja existentes ou criados nesta execucao, por nivel (unidade ou 0 = sistema) e finalidade
        Set<String> comPadrao = new HashSet<>();
        Long usuario = gravar ? escopo.usuarioLogado().getId() : null;
        List<Item> itens = new ArrayList<>();
        for (ModeloEmail m : todos) {
            itens.add(processar(m, escolhidos, comPadrao, gravar, usuario));
        }
        int jaMigrados = contar(itens, Acao.JA_MIGRADO);
        int fabrica = contar(itens, Acao.SUBSTITUIDO_PELA_FABRICA);
        int migrar = contar(itens, Acao.MIGRAR);
        int diferencas = (int) itens.stream().filter(i -> i.acao() == Acao.MIGRAR && !i.identico()).count();
        int desconhecidas = (int) itens.stream()
                .filter(i -> i.acao() == Acao.MIGRAR && !i.variaveisDesconhecidas().isEmpty()).count();
        if (gravar) {
            log.info("Migracao dos modelos de e-mail: {} migrados, {} substituidos pela fabrica, {} ja migrados",
                    migrar, fabrica, jaMigrados);
        }
        return new RelatorioMigracaoEmailDTO(!gravar, LocalDateTime.now(), itens.size(), gravar ? 0 : migrar + fabrica,
                gravar ? migrar : 0, fabrica, jaMigrados, diferencas, desconhecidas, itens);
    }

    private Item processar(ModeloEmail m, Map<String, Long> escolhidos, Set<String> comPadrao, boolean gravar,
            Long usuario) {
        Long unidadeId = m.getUnidade() == null ? null : m.getUnidade().getId();
        String unidadeNome = m.getUnidade() == null ? null : m.getUnidade().getNome();
        if (m.isMigrado() || !templates.findByLegadoModeloId(m.getId()).isEmpty()) {
            List<Long> ids = templates.findByLegadoModeloId(m.getId()).stream().map(TemplateMailing::getId).toList();
            return new Item(m.getId(), m.getNome(), unidadeId, unidadeNome, m.getFinalidade(), List.of(), null,
                    m.isVisual(), m.isAtivo(), Acao.JA_MIGRADO, false, true, List.of(), List.of(), ids,
                    m.getMigradoEm() == null ? "Já tem template ligado." : "Migrado em " + m.getMigradoEm().toLocalDate() + ".");
        }

        List<FinalidadeEmailEvento> alvos = alvos(m.getFinalidade());
        boolean divulgacao = alvos.isEmpty();
        boolean escolhido = !divulgacao && Objects.equals(escolhidos.get(grupo(unidadeId, m.getFinalidade())), m.getId());

        // finalidades em que o template vira o padrao do nivel
        List<FinalidadeEmailEvento> padroes = new ArrayList<>();
        if (escolhido) {
            for (FinalidadeEmailEvento f : alvos) {
                String chave = nivel(unidadeId, f);
                boolean existe = comPadrao.contains(chave) || (unidadeId == null ? templates.padraoDaEmpresa(m.getEmpresaId(), f).isPresent()
                        : templates.padraoDaUnidade(unidadeId, f).isPresent());
                if (!existe) {
                    padroes.add(f);
                }
            }
        }
        if (unidadeId == null && !divulgacao && TemplatesEventoFabrica.original(m) && (padroes.isEmpty() || !escolhido)) {
            // texto que veio com o sistema e nunca foi mexido: os templates de fabrica ja fazem esse papel
            if (gravar) {
                m.setMigradoEm(LocalDateTime.now());
                m.setTemplateId(null);
                modelos.saveAndFlush(m);
                auditoria.registrar("ModeloEmail", m.getId(), AcaoAuditoria.EDICAO, null,
                        Map.of("migrado", true, "substituidoPelaFabrica", true));
            }
            return new Item(m.getId(), m.getNome(), null, null, m.getFinalidade(), nomes(alvos),
                    EscopoTemplate.EVENTO_TRANSACIONAL.name(), m.isVisual(), m.isAtivo(), Acao.SUBSTITUIDO_PELA_FABRICA,
                    false, true, List.of(), List.of(), List.of(),
                    "Texto original do sistema: os templates de fábrica já ocupam o lugar dele.");
        }

        List<FinalidadeEmailEvento> cobertas;
        if (divulgacao) {
            cobertas = List.of(FinalidadeEmailEvento.COMUNICADO_PARTICIPANTES);
        } else if (!padroes.isEmpty()) {
            cobertas = padroes;
        } else {
            cobertas = List.of(alvos.get(0));
        }
        List<TemplateMailing> novos = new ArrayList<>();
        for (FinalidadeEmailEvento f : cobertas) {
            TemplateMailing t = template(m, f, divulgacao, cobertas.size() > 1);
            t.setPadrao(padroes.contains(f) && m.isAtivo());
            if (t.isPadrao()) {
                comPadrao.add(nivel(unidadeId, f));
            }
            novos.add(t);
        }

        // confere o e-mail com dados de exemplo: o modelo antigo e o template novo
        ContextoEmail.Contexto ctx = contexto.ficticio(unidadeId, unidadeNome);
        List<String> diferencas = comparar(m, novos.get(0), ctx);
        List<String> desconhecidas = variaveis.problemas(ContextoVariaveis.EVENTO_INSCRICAO, unidadeId, m.getAssunto(),
                m.getCorpoHtml());

        List<Long> ids = List.of();
        if (gravar) {
            ids = new ArrayList<>();
            for (TemplateMailing t : novos) {
                t.setCriadoPor(usuario);
                t.setAtualizadoPor(usuario);
                templates.saveAndFlush(t);
                ids.add(t.getId());
                auditoria.registrar("TemplateMailing", t.getId(), AcaoAuditoria.CRIACAO, null,
                        Map.of("migradoDoModelo", m.getId(), "nome", t.getNome(), "finalidade", t.getFinalidade().name(),
                                "padrao", t.isPadrao()));
            }
            m.setMigradoEm(LocalDateTime.now());
            m.setTemplateId(ids.get(0));
            modelos.saveAndFlush(m);
            auditoria.registrar("ModeloEmail", m.getId(), AcaoAuditoria.EDICAO, null,
                    Map.of("migrado", true, "templateIds", ids));
        }
        String obs;
        if (divulgacao) {
            obs = "Vira template de divulgação, para começar as campanhas do evento.";
        } else if (!padroes.isEmpty() && m.isAtivo()) {
            obs = "Passa a ser o padrão " + (unidadeId == null ? "do sistema" : "da unidade") + " nestes e-mails.";
        } else if (!m.isAtivo()) {
            obs = "Estava desativado: vira um template desativado.";
        } else {
            obs = "Não é o modelo em uso: vira um template comum, para consulta.";
        }
        return new Item(m.getId(), m.getNome(), unidadeId, unidadeNome, m.getFinalidade(), nomes(cobertas),
                novos.get(0).getEscopo().name(), m.isVisual(), m.isAtivo(), Acao.MIGRAR,
                novos.stream().anyMatch(TemplateMailing::isPadrao), diferencas.isEmpty(), diferencas, desconhecidas, ids,
                obs);
    }

    /** O template equivalente ao modelo antigo, para uma finalidade. */
    static TemplateMailing template(ModeloEmail m, FinalidadeEmailEvento f, boolean divulgacao, boolean variasFinalidades) {
        TemplateMailing t = new TemplateMailing();
        t.setEmpresaId(m.getEmpresaId());
        t.setUnidadeId(m.getUnidade() == null ? null : m.getUnidade().getId());
        String nome = variasFinalidades ? m.getNome() + " · " + f.rotulo() : m.getNome();
        t.setNome(nome.length() > 120 ? nome.substring(0, 120) : nome);
        t.setDescricao("Migrado do modelo antigo \"" + abreviar(m.getNome(), 200) + "\".");
        t.setCategoria(divulgacao ? CategoriaTemplate.COMUNICADO : CategoriaTemplate.INSTITUCIONAL);
        t.setModoEdicao(ModoEdicao.LIVRE);
        t.setEscopo(divulgacao ? EscopoTemplate.EVENTO_DIVULGACAO : EscopoTemplate.EVENTO_TRANSACIONAL);
        t.setFinalidade(f);
        t.setAssunto(abreviar(m.getAssunto(), 250));
        t.setAtivo(m.isAtivo());
        t.setLegadoModeloId(m.getId());
        if (m.isVisual()) {
            t.setConteudoJson(m.getEditorJson());
            t.setMjml(m.getEditorJson() == null
                    ? "<mjml><mj-body><mj-raw>" + m.getCorpoHtml() + "</mj-raw></mj-body></mjml>" : null);
            t.setHtmlCompilado(m.getCorpoHtml());
        } else {
            ResolvedorTemplateEmail.Documento d = ResolvedorTemplateEmail.documentoDoModeloSimples(m.getCorpoHtml());
            t.setMjml(d.mjml());
            t.setHtmlCompilado(d.html());
        }
        return t;
    }

    /** Diferencas visiveis entre o e-mail do modelo antigo e o do template (vazio = identico). */
    List<String> comparar(ModeloEmail m, TemplateMailing t, ContextoEmail.Contexto ctx) {
        List<String> r = new ArrayList<>();
        try {
            ResolvedorTemplateEmail.Renderizado antes = resolvedor.renderizar(
                    new Resolucao(com.nexordem.enumerator.OrigemTemplateEmail.LEGADO, null, m), ctx);
            ResolvedorTemplateEmail.Renderizado depois = ResolvedorTemplateEmail.renderizarTemplate(t.getAssunto(),
                    t.getPreHeader(), t.getHtmlCompilado(), t.getFinalidade(), ctx);
            if (!Objects.equals(antes.assunto(), depois.assunto())) {
                r.add("Assunto: \"" + antes.assunto() + "\" passa a ser \"" + depois.assunto() + "\".");
            }
            Document a = Jsoup.parse(antes.html());
            Document d = Jsoup.parse(depois.html());
            if (!texto(a).equals(texto(d))) {
                r.add("Texto: \"" + abreviar(texto(a), 140) + "\" passa a ser \"" + abreviar(texto(d), 140) + "\".");
            }
            List<String> imgA = a.select("img[src]").eachAttr("src");
            List<String> imgD = d.select("img[src]").eachAttr("src");
            if (!imgA.equals(imgD)) {
                r.add("Imagens: " + imgA.size() + " antes, " + imgD.size() + " depois.");
            }
            List<String> linkA = a.select("a[href]").eachAttr("href");
            List<String> linkD = d.select("a[href]").eachAttr("href");
            if (!linkA.equals(linkD)) {
                r.add("Links: " + String.join(", ", linkA) + " passam a ser " + String.join(", ", linkD) + ".");
            }
        } catch (RuntimeException e) {
            r.add("Não foi possível comparar: " + e.getMessage());
        }
        return r;
    }

    private static String texto(Document d) {
        return d.text().replace(' ', ' ').replaceAll("\\s+", " ").trim();
    }

    // ------------------------------------------------------------------ apoio

    /** O modelo que os envios escolhem hoje em cada unidade (ou no sistema) e finalidade antiga. */
    static Map<String, Long> escolhidos(List<ModeloEmail> todos) {
        Map<String, ModeloEmail> r = new LinkedHashMap<>();
        for (ModeloEmail m : todos) {
            if (!m.isAtivo() || m.isMigrado()) {
                continue;
            }
            String g = grupo(m.getUnidade() == null ? null : m.getUnidade().getId(), m.getFinalidade());
            ModeloEmail atual = r.get(g);
            if (atual == null || (m.getAtualizadoEm() != null && atual.getAtualizadoEm() != null
                    && m.getAtualizadoEm().isAfter(atual.getAtualizadoEm()))) {
                r.put(g, m);
            }
        }
        Map<String, Long> ids = new HashMap<>();
        r.forEach((k, v) -> ids.put(k, v.getId()));
        return ids;
    }

    /** E-mails novos dos eventos que usavam o modelo antigo desta finalidade (vazio = divulgacao). */
    static List<FinalidadeEmailEvento> alvos(FinalidadeEmail antiga) {
        return Arrays.stream(FinalidadeEmailEvento.values())
                .filter(f -> f.legado() == antiga && ResolvedorTemplateEmail.temLegado(f)).toList();
    }

    private static String grupo(Long unidadeId, FinalidadeEmail f) {
        return (unidadeId == null ? 0 : unidadeId) + ":" + f;
    }

    private static String nivel(Long unidadeId, FinalidadeEmailEvento f) {
        return (unidadeId == null ? 0 : unidadeId) + ":" + f;
    }

    private static List<String> nomes(List<FinalidadeEmailEvento> fs) {
        return fs.stream().map(FinalidadeEmailEvento::name).toList();
    }

    private static int contar(List<Item> itens, Acao a) {
        return (int) itens.stream().filter(i -> i.acao() == a).count();
    }

    private static String abreviar(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }
}

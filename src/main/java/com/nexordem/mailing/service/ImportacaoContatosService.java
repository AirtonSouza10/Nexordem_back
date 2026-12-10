package com.nexordem.mailing.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.ConfiguracaoImportacaoDTO;
import com.nexordem.mailing.dto.ImportacaoContatosDTO;
import com.nexordem.mailing.dto.LinhaImportacaoDTO;
import com.nexordem.mailing.dto.PreviaImportacaoDTO;
import com.nexordem.mailing.entidade.CategoriaContato;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.entidade.ImportacaoContatos;
import com.nexordem.mailing.enumerator.AcaoDuplicado;
import com.nexordem.mailing.enumerator.OrigemContato;
import com.nexordem.mailing.repository.CategoriaContatoRepository;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.mailing.repository.ImportacaoContatosRepository;
import com.nexordem.service.AuditoriaService;
import com.nexordem.service.ExportacaoService;
import com.nexordem.utils.PlanilhaXlsx;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Importacao de contatos em passos: envio do arquivo (lido uma vez e guardado), mapeamento das colunas, previa com
 * a situacao de cada linha e confirmacao (com relatorio para baixar).
 */
@Service
@RequiredArgsConstructor
public class ImportacaoContatosService {

    public static final int MAX_LINHAS = 10_000;
    public static final long TAMANHO_MAXIMO = 10L * 1024 * 1024;
    public static final List<String> CAMPOS = List.of("nome", "email", "telefone", "organizacao", "cargo", "cidade",
            "uf", "categoria");

    static final String NOVO = "NOVO";
    static final String ATUALIZAR = "ATUALIZAR";
    static final String IGNORAR = "IGNORAR";
    static final String ERRO = "ERRO";

    /** Nomes de coluna reconhecidos para sugerir o mapeamento (ja normalizados). */
    private static final Map<String, List<String>> SINONIMOS = Map.of(
            "nome", List.of("nome", "nome completo", "name", "contato"),
            "email", List.of("email", "e-mail", "e mail", "endereco de email", "correio eletronico", "mail"),
            "telefone", List.of("telefone", "celular", "fone", "whatsapp", "phone", "tel"),
            "organizacao", List.of("organizacao", "empresa", "escritorio", "instituicao", "orgao"),
            "cargo", List.of("cargo", "funcao", "profissao"),
            "cidade", List.of("cidade", "municipio"),
            "uf", List.of("uf", "estado"),
            "categoria", List.of("categoria", "area", "area de interesse", "lista", "grupo", "segmento"));

    private final ImportacaoContatosRepository repository;
    private final ContatoRepository contatos;
    private final CategoriaContatoRepository categoriasRepo;
    private final CategoriaContatoService categorias;
    private final ContatoService contatoService;
    private final SupressaoService supressao;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;
    private final ObjectMapper json;

    @Transactional
    public ImportacaoContatosDTO enviar(Long unidadeId, MultipartFile arquivo) {
        acesso.exigir(unidadeId);
        if (arquivo == null || arquivo.isEmpty()) {
            throw new NegocioException("ARQUIVO_OBRIGATORIO", "Envie a planilha.");
        }
        if (arquivo.getSize() > TAMANHO_MAXIMO) {
            throw new NegocioException("ARQUIVO_GRANDE", "A planilha deve ter até 10 MB.");
        }
        byte[] bytes;
        try {
            bytes = arquivo.getBytes();
        } catch (IOException e) {
            throw new NegocioException("ARQUIVO_INVALIDO", "Não foi possível ler o arquivo.");
        }
        List<List<String>> todas = LeitorPlanilha.ler(arquivo.getOriginalFilename(), bytes, MAX_LINHAS);
        List<String> cabecalho = cabecalho(todas.get(0));
        List<List<String>> linhas = todas.subList(1, todas.size());
        ImportacaoContatos imp = new ImportacaoContatos();
        imp.setUnidadeId(unidadeId);
        String nome = arquivo.getOriginalFilename() == null ? "planilha" : arquivo.getOriginalFilename();
        imp.setNomeArquivo(nome.length() > 200 ? nome.substring(0, 200) : nome);
        imp.setCabecalho(json.writeValueAsString(cabecalho));
        imp.setLinhas(json.writeValueAsString(linhas));
        imp.setCriadoPor(acesso.usuarioId());
        repository.save(imp);
        return new ImportacaoContatosDTO(imp.getId(), imp.getNomeArquivo(), cabecalho,
                linhas.subList(0, Math.min(5, linhas.size())), linhas.size(), sugerir(cabecalho));
    }

    @Transactional(readOnly = true)
    public PreviaImportacaoDTO previa(Long id, ConfiguracaoImportacaoDTO cfg) {
        ImportacaoContatos imp = carregar(id);
        Analise a = analisar(imp, cfg);
        return a.previa();
    }

    @Transactional
    public PreviaImportacaoDTO confirmar(Long id, ConfiguracaoImportacaoDTO cfg) {
        ImportacaoContatos imp = carregar(id);
        if (ImportacaoContatos.CONCLUIDA.equals(imp.getStatus())) {
            throw new NegocioException("IMPORTACAO_CONCLUIDA", "Esta importação já foi confirmada.");
        }
        Analise a = analisar(imp, cfg);
        Map<String, CategoriaContato> criadas = new HashMap<>();
        for (String nome : a.categoriasNovas) {
            criadas.put(CategoriaContatoService.normalizar(nome), categorias.nova(imp.getUnidadeId(), nome, null, null));
        }
        LocalDateTime agora = LocalDateTime.now();
        List<Contato> salvar = new ArrayList<>();
        for (Plano p : a.planos) {
            if (!NOVO.equals(p.situacao) && !ATUALIZAR.equals(p.situacao)) {
                continue;
            }
            CategoriaContato cat = p.categoria != null ? p.categoria
                    : criadas.get(CategoriaContatoService.normalizar(p.categoriaNova));
            Contato c = p.existente;
            if (c == null) {
                c = new Contato();
                c.setUnidadeId(imp.getUnidadeId());
                c.setOrigem(OrigemContato.IMPORTACAO);
                c.setBaseLegalLgpd(cfg.baseLegalLgpd());
                c.setCriadoPor(acesso.usuarioId());
                if (cfg.baseLegalLgpd() == com.nexordem.mailing.enumerator.BaseLegalLgpd.CONSENTIMENTO) {
                    c.setConsentimentoEm(agora);
                }
            }
            Map<String, String> extras = new LinkedHashMap<>(p.existente == null ? Map.of() : contatoService.extras(c));
            extras.putAll(p.extras);
            contatoService.preencher(c, cat, p.nome, p.email, p.v("telefone", c.getTelefone()),
                    p.v("organizacao", c.getOrganizacao()), p.v("cargo", c.getCargo()), p.v("cidade", c.getCidade()),
                    p.v("uf", c.getUf()), c.getPessoaId(), extras);
            if (p.existente == null) {
                contatoService.aplicarSupressao(c);
            }
            salvar.add(c);
        }
        contatos.saveAll(salvar);
        contatos.flush();
        PreviaImportacaoDTO relatorio = a.previa();
        imp.setRelatorio(json.writeValueAsString(relatorio));
        imp.setStatus(ImportacaoContatos.CONCLUIDA);
        imp.setLinhas("[]"); // os dados ja estao nos contatos; o relatorio guarda o resumo por linha
        repository.save(imp);
        auditoria.registrar(ContatoService.ENTIDADE, null, AcaoAuditoria.CRIACAO, null,
                Map.of("importacao", imp.getId(), "arquivo", imp.getNomeArquivo(), "novos", relatorio.novos(),
                        "atualizados", relatorio.atualizar(), "ignorados", relatorio.ignorados(), "erros",
                        relatorio.erros()));
        return relatorio;
    }

    /** Relatorio final (.xlsx) com a situacao de cada linha. */
    @Transactional(readOnly = true)
    public ExportacaoService.Arquivo relatorio(Long id) {
        ImportacaoContatos imp = carregar(id);
        if (imp.getRelatorio() == null) {
            throw new NegocioException("IMPORTACAO_PENDENTE", "A importação ainda não foi confirmada.");
        }
        PreviaImportacaoDTO r = json.readValue(imp.getRelatorio(), PreviaImportacaoDTO.class);
        List<List<Object>> linhas = new ArrayList<>();
        for (LinhaImportacaoDTO l : r.linhas()) {
            linhas.add(List.of(l.linha(), nn(l.nome()), nn(l.email()), nn(l.categoria()), rotulo(l.situacao()),
                    nn(l.mensagem())));
        }
        try (PlanilhaXlsx p = new PlanilhaXlsx()) {
            p.aba("Resumo", List.of("Item", "Quantidade"), List.of(List.of("Linhas", r.total()),
                    List.of("Novos", r.novos()), List.of("Atualizados", r.atualizar()),
                    List.of("Ignorados", r.ignorados()), List.of("Com erro", r.erros())), null);
            p.aba("Linhas", List.of("Linha", "Nome", "E-mail", "Categoria", "Situação", "Mensagem"), linhas, null);
            return new ExportacaoService.Arquivo("importacao-contatos-" + id + ".xlsx", p.bytes());
        }
    }

    // ------------------------------------------------------------------

    private ImportacaoContatos carregar(Long id) {
        ImportacaoContatos imp = repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Importação", id));
        acesso.exigir(imp.getUnidadeId());
        return imp;
    }

    private static final class Plano {
        int linha;
        String nome;
        String email;
        String categoriaTexto;
        CategoriaContato categoria;
        String categoriaNova;
        Contato existente;
        String situacao;
        String mensagem;
        Map<String, String> valores = new HashMap<>();
        Map<String, String> extras = new LinkedHashMap<>();

        /** Valor da planilha ou, vazio, o que o contato ja tinha. */
        String v(String campo, String atual) {
            String s = valores.get(campo);
            return s == null || s.isBlank() ? atual : s;
        }

        LinhaImportacaoDTO dto() {
            String cat = categoria != null ? categoria.getNome() : categoriaNova != null ? categoriaNova : categoriaTexto;
            return new LinhaImportacaoDTO(linha, nome, email, cat, situacao, mensagem);
        }
    }

    private static final class Analise {
        List<Plano> planos = new ArrayList<>();
        Set<String> categoriasNovas = new LinkedHashSet<>();

        PreviaImportacaoDTO previa() {
            int novos = 0, atualizar = 0, ignorados = 0, erros = 0;
            for (Plano p : planos) {
                switch (p.situacao) {
                    case NOVO -> novos++;
                    case ATUALIZAR -> atualizar++;
                    case IGNORAR -> ignorados++;
                    default -> erros++;
                }
            }
            return new PreviaImportacaoDTO(planos.size(), novos, atualizar, ignorados, erros,
                    List.copyOf(categoriasNovas), planos.stream().map(Plano::dto).toList());
        }
    }

    private Analise analisar(ImportacaoContatos imp, ConfiguracaoImportacaoDTO cfg) {
        List<String> cabecalho = json.readValue(imp.getCabecalho(), new TypeReference<List<String>>() {
        });
        List<List<String>> linhas = json.readValue(imp.getLinhas(), new TypeReference<List<List<String>>>() {
        });
        Map<String, Integer> mapa = cfg.mapeamento() == null ? Map.of() : cfg.mapeamento();
        for (var e : mapa.entrySet()) {
            if (!CAMPOS.contains(e.getKey())) {
                throw new NegocioException("CAMPO_INVALIDO", "Campo desconhecido no mapeamento: " + e.getKey());
            }
            if (e.getValue() != null && (e.getValue() < 0 || e.getValue() >= cabecalho.size())) {
                throw new NegocioException("COLUNA_INVALIDA", "Coluna inválida para o campo " + e.getKey() + ".");
            }
        }
        if (mapa.get("email") == null) {
            throw new NegocioException("EMAIL_NAO_MAPEADO", "Indique a coluna do e-mail.");
        }
        Integer colCategoria = mapa.get("categoria");
        CategoriaContato padrao = cfg.categoriaId() == null ? null
                : categorias.destinoDaUnidade(cfg.categoriaId(), imp.getUnidadeId());
        if (colCategoria == null && padrao == null) {
            throw new NegocioException("CATEGORIA_OBRIGATORIA",
                    "Escolha a categoria de destino ou a coluna com o nome da categoria.");
        }
        Map<Integer, String> extrasCfg = cfg.extras() == null ? Map.of() : cfg.extras();
        Map<Integer, String> extras = new LinkedHashMap<>();
        for (var e : extrasCfg.entrySet()) {
            if (e.getKey() == null || e.getKey() < 0 || e.getKey() >= cabecalho.size()) {
                continue;
            }
            String chave = e.getValue() == null || e.getValue().isBlank() ? ContatoService.chaveExtra(cabecalho.get(e.getKey()))
                    : e.getValue().trim();
            extras.put(e.getKey(), chave);
        }
        ContatoService.validarExtras(extras.values().stream().collect(LinkedHashMap::new, (m, k) -> m.put(k, ""),
                Map::putAll));

        Map<String, CategoriaContato> porNome = new HashMap<>();
        for (CategoriaContato c : categoriasRepo.findByUnidadeIdOrderByNomeAsc(imp.getUnidadeId())) {
            porNome.put(c.getNomeNormalizado(), c);
        }
        Set<String> emails = new HashSet<>();
        for (List<String> l : linhas) {
            emails.add(EmailsMailing.normalizar(celula(l, mapa.get("email"))));
        }
        emails.remove("");
        Map<String, Contato> existentes = new HashMap<>();
        List<String> listaEmails = new ArrayList<>(emails);
        for (int i = 0; i < listaEmails.size(); i += 1000) {
            for (Contato c : contatos.findByUnidadeIdAndEmailNormalizadoIn(imp.getUnidadeId(),
                    listaEmails.subList(i, Math.min(i + 1000, listaEmails.size())))) {
                existentes.put(c.getEmailNormalizado(), c);
            }
        }
        Set<String> suprimidos = supressao.suprimidos(imp.getUnidadeId(), emails);

        Analise a = new Analise();
        Map<String, Integer> vistos = new HashMap<>();
        for (int i = 0; i < linhas.size(); i++) {
            List<String> l = linhas.get(i);
            Plano p = new Plano();
            p.linha = i + 2; // linha 1 = cabecalho
            for (var campo : mapa.entrySet()) {
                if (campo.getValue() != null) {
                    p.valores.put(campo.getKey(), celula(l, campo.getValue()));
                }
            }
            for (var e : extras.entrySet()) {
                String v = celula(l, e.getKey());
                if (!v.isBlank()) {
                    p.extras.put(e.getValue(), v);
                }
            }
            p.email = p.valores.getOrDefault("email", "");
            String normal = EmailsMailing.normalizar(p.email);
            p.nome = p.valores.getOrDefault("nome", "");
            if (p.nome.isBlank()) {
                p.nome = normal.contains("@") ? normal.substring(0, normal.indexOf('@')) : "";
            }
            a.planos.add(p);
            if (normal.isEmpty()) {
                erro(p, "E-mail em branco");
                continue;
            }
            if (!EmailsMailing.valido(normal)) {
                erro(p, "E-mail inválido");
                continue;
            }
            Integer anterior = vistos.putIfAbsent(normal, p.linha);
            if (anterior != null) {
                p.situacao = IGNORAR;
                p.mensagem = "E-mail repetido na planilha (linha " + anterior + ")";
                continue;
            }
            // categoria
            p.categoriaTexto = colCategoria == null ? null : p.valores.getOrDefault("categoria", "").trim();
            if (p.categoriaTexto != null && !p.categoriaTexto.isEmpty()) {
                String n = CategoriaContatoService.normalizar(p.categoriaTexto);
                p.categoria = porNome.get(n);
                if (p.categoria == null) {
                    if (!Boolean.TRUE.equals(cfg.criarCategorias())) {
                        erro(p, "Categoria \"" + p.categoriaTexto + "\" não existe");
                        continue;
                    }
                    if (p.categoriaTexto.length() > 80) {
                        erro(p, "Nome de categoria com mais de 80 caracteres");
                        continue;
                    }
                    p.categoriaNova = a.categoriasNovas.stream()
                            .filter(c -> CategoriaContatoService.normalizar(c).equals(n)).findFirst()
                            .orElseGet(() -> {
                                String limpo = p.categoriaTexto.replaceAll("\\s+", " ");
                                a.categoriasNovas.add(limpo);
                                return limpo;
                            });
                }
            } else if (padrao != null) {
                p.categoria = padrao;
            } else {
                erro(p, "Sem categoria (coluna vazia e nenhuma categoria padrão escolhida)");
                continue;
            }
            Contato existente = existentes.get(normal);
            if (existente != null) {
                if (cfg.acaoDuplicado() == AcaoDuplicado.IGNORAR) {
                    p.situacao = IGNORAR;
                    p.mensagem = "Já é contato (" + existente.getCategoria().getNome() + ")";
                    continue;
                }
                p.existente = existente;
                p.situacao = ATUALIZAR;
                String destino = p.categoria != null ? p.categoria.getNome() : p.categoriaNova;
                p.mensagem = existente.getCategoria().getNome().equals(destino) ? "Atualiza os dados"
                        : "Atualiza os dados e move de \"" + existente.getCategoria().getNome() + "\"";
                continue;
            }
            if (suprimidos.contains(normal)) {
                p.situacao = IGNORAR;
                p.mensagem = "Na lista de supressão (pediu para não receber ou bounce)";
                continue;
            }
            if (p.nome.length() > 200) {
                p.nome = p.nome.substring(0, 200);
            }
            p.situacao = NOVO;
        }
        // categorias novas so contam se alguma linha valida as usa
        Set<String> usadas = new HashSet<>();
        for (Plano p : a.planos) {
            if (p.categoriaNova != null && (NOVO.equals(p.situacao) || ATUALIZAR.equals(p.situacao))) {
                usadas.add(p.categoriaNova);
            }
        }
        a.categoriasNovas.retainAll(usadas);
        return a;
    }

    private static void erro(Plano p, String msg) {
        p.situacao = ERRO;
        p.mensagem = msg;
    }

    private static String celula(List<String> linha, Integer col) {
        if (col == null || col < 0 || col >= linha.size()) {
            return "";
        }
        String v = linha.get(col);
        return v == null ? "" : v.trim();
    }

    private static List<String> cabecalho(List<String> bruto) {
        List<String> r = new ArrayList<>();
        for (int i = 0; i < bruto.size(); i++) {
            String c = bruto.get(i) == null ? "" : bruto.get(i).trim();
            r.add(c.isEmpty() ? "Coluna " + (i + 1) : c);
        }
        return r;
    }

    static Map<String, Integer> sugerir(List<String> cabecalho) {
        Map<String, Integer> r = new LinkedHashMap<>();
        for (String campo : CAMPOS) {
            for (int i = 0; i < cabecalho.size(); i++) {
                String n = TextoUtils.normalizar(cabecalho.get(i)).replace('_', ' ');
                if (SINONIMOS.get(campo).contains(n) && !r.containsValue(i)) {
                    r.put(campo, i);
                    break;
                }
            }
        }
        return r;
    }

    private static Object nn(String s) {
        return s == null ? "" : s;
    }

    private static String rotulo(String situacao) {
        return switch (situacao) {
            case NOVO -> "Novo";
            case ATUALIZAR -> "Atualizado";
            case IGNORAR -> "Ignorado";
            default -> "Erro";
        };
    }
}

package com.nexordem.mailing.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.ContatoDTO;
import com.nexordem.mailing.dto.ContatoRequestDTO;
import com.nexordem.mailing.dto.LoteContatosDTO;
import com.nexordem.mailing.dto.ResultadoLoteContatosDTO;
import com.nexordem.mailing.dto.StatusContatoRequestDTO;
import com.nexordem.mailing.entidade.CategoriaContato;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.entidade.SupressaoEmail;
import com.nexordem.mailing.enumerator.BaseLegalLgpd;
import com.nexordem.mailing.enumerator.MotivoSupressao;
import com.nexordem.mailing.enumerator.OrigemContato;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.mailing.repository.SupressaoEmailRepository;
import com.nexordem.service.AuditoriaService;
import com.nexordem.service.ExportacaoService;
import com.nexordem.utils.PlanilhaXlsx;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Contatos do mailing. Regras: exatamente uma categoria (da mesma unidade) por contato; e-mail normalizado e
 * unico por unidade; base legal obrigatoria; descadastrado so volta a ATIVO com novo consentimento registrado.
 */
@Service
@RequiredArgsConstructor
public class ContatoService {

    static final String ENTIDADE = "Contato";
    public static final int MAX_CAMPOS_EXTRAS = 30;
    private static final java.util.regex.Pattern CHAVE_EXTRA = java.util.regex.Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{0,39}$");
    /** Chaves reservadas: ja sao variaveis do contato. */
    private static final Set<String> RESERVADAS = Set.of("nome", "primeiroNome", "email", "telefone", "organizacao",
            "cargo", "cidade", "uf", "categoria", "id");

    private final ContatoRepository repository;
    private final SupressaoEmailRepository supressaoRepository;
    private final CategoriaContatoService categorias;
    private final SupressaoService supressao;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;
    private final ObjectMapper json;

    public record Filtro(Long unidadeId, String termo, Long categoriaId, StatusContato status) {
    }

    @Transactional(readOnly = true)
    public Page<ContatoDTO> listar(Filtro f, Pageable pageable) {
        acesso.exigir(f.unidadeId());
        Page<Contato> pagina = repository.findAll(especificacao(f), pageable);
        Set<String> suprimidos = supressao.suprimidos(f.unidadeId(),
                pagina.getContent().stream().map(Contato::getEmailNormalizado).toList());
        return pagina.map(c -> toDto(c, suprimidos.contains(c.getEmailNormalizado())));
    }

    @Transactional(readOnly = true)
    public ContatoDTO buscar(Long id) {
        Contato c = carregar(id);
        return toDto(c, supressao.suprimido(c.getUnidadeId(), c.getEmailNormalizado()));
    }

    @Transactional
    public ContatoDTO criar(ContatoRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        CategoriaContato categoria = categorias.destinoDaUnidade(dto.categoriaId(), dto.unidadeId());
        String email = emailValido(dto.email());
        if (repository.findByUnidadeIdAndEmailNormalizado(dto.unidadeId(), email).isPresent()) {
            throw new NegocioException("CONTATO_DUPLICADO", "Já existe um contato com este e-mail nesta unidade.");
        }
        exigirConsentimento(dto.baseLegalLgpd(), dto.consentimento());
        Contato c = new Contato();
        c.setUnidadeId(dto.unidadeId());
        c.setOrigem(OrigemContato.MANUAL);
        c.setCriadoPor(acesso.usuarioId());
        preencher(c, categoria, dto.nome(), dto.email(), dto.telefone(), dto.organizacao(), dto.cargo(), dto.cidade(),
                dto.uf(), dto.pessoaId(), dto.camposExtras());
        c.setBaseLegalLgpd(dto.baseLegalLgpd());
        if (dto.consentimento()) {
            c.setConsentimentoEm(LocalDateTime.now());
        }
        aplicarSupressao(c);
        repository.saveAndFlush(c);
        ContatoDTO r = buscar(c.getId());
        auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.CRIACAO, null, r);
        return r;
    }

    @Transactional
    public ContatoDTO atualizar(Long id, ContatoRequestDTO dto) {
        Contato c = carregar(id);
        if (!c.getUnidadeId().equals(dto.unidadeId())) {
            throw new NegocioException("UNIDADE_IMUTAVEL", "O contato não pode mudar de unidade.");
        }
        CategoriaContato categoria = categorias.destinoDaUnidade(dto.categoriaId(), c.getUnidadeId());
        String email = emailValido(dto.email());
        if (repository.existsByUnidadeIdAndEmailNormalizadoAndIdNot(c.getUnidadeId(), email, id)) {
            throw new NegocioException("CONTATO_DUPLICADO", "Já existe um contato com este e-mail nesta unidade.");
        }
        ContatoDTO antes = buscar(id);
        boolean trocouEmail = !email.equals(c.getEmailNormalizado());
        preencher(c, categoria, dto.nome(), dto.email(), dto.telefone(), dto.organizacao(), dto.cargo(), dto.cidade(),
                dto.uf(), dto.pessoaId(), dto.camposExtras());
        if (dto.baseLegalLgpd() != c.getBaseLegalLgpd()) {
            exigirConsentimento(dto.baseLegalLgpd(), dto.consentimento() || c.getConsentimentoEm() != null);
            c.setBaseLegalLgpd(dto.baseLegalLgpd());
        }
        if (dto.consentimento()) {
            c.setConsentimentoEm(LocalDateTime.now());
        }
        if (trocouEmail) {
            aplicarSupressao(c);
        }
        repository.saveAndFlush(c);
        ContatoDTO depois = buscar(id);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public ContatoDTO alterarStatus(Long id, StatusContatoRequestDTO dto) {
        Contato c = carregar(id);
        ContatoDTO antes = buscar(id);
        StatusContato novo = dto.status();
        if (novo == c.getStatus()) {
            return antes;
        }
        switch (novo) {
            case ATIVO -> reativar(c, dto.consentiu());
            case DESCADASTRADO -> {
                supressao.suprimir(c.getUnidadeId(), c.getEmailNormalizado(), MotivoSupressao.DESCADASTRO,
                        "Descadastrado manualmente", acesso.usuarioId());
                c.setStatus(StatusContato.DESCADASTRADO);
                c.setDescadastradoEm(LocalDateTime.now());
                c.setMotivoDescadastro(dto.motivo() == null || dto.motivo().isBlank() ? null : dto.motivo().trim());
            }
            case BOUNCE -> {
                supressao.suprimir(c.getUnidadeId(), c.getEmailNormalizado(), MotivoSupressao.BOUNCE,
                        "Marcado manualmente", acesso.usuarioId());
                c.setStatus(StatusContato.BOUNCE);
            }
            case INVALIDO -> c.setStatus(StatusContato.INVALIDO);
        }
        repository.saveAndFlush(c);
        ContatoDTO depois = buscar(id);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    private void reativar(Contato c, boolean novoConsentimento) {
        if (c.getStatus() == StatusContato.DESCADASTRADO) {
            if (!novoConsentimento) {
                throw new NegocioException("CONSENTIMENTO_NECESSARIO",
                        "Este contato pediu para não receber e-mails. Só é possível reativá-lo registrando um novo consentimento.");
            }
            c.setBaseLegalLgpd(BaseLegalLgpd.CONSENTIMENTO);
            c.setConsentimentoEm(LocalDateTime.now());
            c.setDescadastradoEm(null);
            c.setMotivoDescadastro(null);
            supressao.liberarPorConsentimento(c.getUnidadeId(), c.getEmailNormalizado());
        }
        var s = supressaoRepository.findByUnidadeIdAndEmail(c.getUnidadeId(), c.getEmailNormalizado());
        if (s.isPresent()) {
            throw new NegocioException("EMAIL_SUPRIMIDO", "O e-mail está na lista de supressão ("
                    + s.get().getMotivo().name().toLowerCase() + "). Remova-o de lá antes de reativar.");
        }
        c.setStatus(StatusContato.ATIVO);
    }

    @Transactional
    public void excluir(Long id) {
        Contato c = carregar(id);
        ContatoDTO antes = buscar(id);
        repository.delete(c);
        repository.flush();
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    @Transactional
    public ResultadoLoteContatosDTO lote(LoteContatosDTO dto) {
        acesso.exigir(dto.unidadeId());
        List<Contato> lista = repository.findByIdInAndUnidadeId(dto.ids(), dto.unidadeId());
        switch (dto.acao()) {
            case MOVER -> {
                CategoriaContato destino = categorias.destinoDaUnidade(dto.categoriaId(), dto.unidadeId());
                lista.forEach(c -> c.setCategoria(destino));
                repository.saveAll(lista);
                auditoria.registrar(ENTIDADE, null, AcaoAuditoria.EDICAO, null, Map.of("acao", "MOVER_LOTE",
                        "categoriaId", destino.getId(), "ids", lista.stream().map(Contato::getId).toList()));
            }
            case EXCLUIR -> {
                repository.deleteAll(lista);
                auditoria.registrar(ENTIDADE, null, AcaoAuditoria.EXCLUSAO, null, Map.of("acao", "EXCLUIR_LOTE",
                        "contatos", lista.stream().map(c -> c.getId() + " " + c.getEmailNormalizado()).toList()));
            }
        }
        repository.flush();
        return new ResultadoLoteContatosDTO(lista.size());
    }

    /** Planilha com os contatos do filtro (ou so os ids informados). */
    @Transactional
    public ExportacaoService.Arquivo exportar(Filtro f, List<Long> ids) {
        acesso.exigir(f.unidadeId());
        List<Contato> lista = ids != null && !ids.isEmpty() ? repository.findByIdInAndUnidadeId(ids, f.unidadeId())
                : repository.findAll(especificacao(f), PageRequest.of(0, 50_000, Sort.by("nome"))).getContent();
        Set<String> extras = new java.util.TreeSet<>();
        List<Map<String, String>> extrasPorContato = new ArrayList<>();
        for (Contato c : lista) {
            Map<String, String> e = extras(c);
            extras.addAll(e.keySet());
            extrasPorContato.add(e);
        }
        List<String> colunas = new ArrayList<>(List.of("Nome", "E-mail", "Categoria", "Status", "Telefone",
                "Organização", "Cargo", "Cidade", "UF", "Base legal", "Origem", "Consentimento em", "Cadastrado em"));
        colunas.addAll(extras);
        List<List<Object>> linhas = new ArrayList<>();
        for (int i = 0; i < lista.size(); i++) {
            Contato c = lista.get(i);
            List<Object> l = new ArrayList<>(List.of(c.getNome(), c.getEmail(), c.getCategoria().getNome(),
                    c.getStatus().name(), nn(c.getTelefone()), nn(c.getOrganizacao()), nn(c.getCargo()),
                    nn(c.getCidade()), nn(c.getUf()), c.getBaseLegalLgpd().name(), c.getOrigem().name()));
            l.add(c.getConsentimentoEm() == null ? "" : c.getConsentimentoEm());
            l.add(c.getCriadoEm());
            for (String k : extras) {
                l.add(extrasPorContato.get(i).getOrDefault(k, ""));
            }
            linhas.add(l);
        }
        try (PlanilhaXlsx p = new PlanilhaXlsx()) {
            p.aba("Contatos", colunas, linhas, null);
            auditoria.registrar(ENTIDADE, null, AcaoAuditoria.EXPORTACAO, null,
                    Map.of("unidadeId", f.unidadeId(), "quantidade", lista.size()));
            return new ExportacaoService.Arquivo("contatos-mailing.xlsx", p.bytes());
        }
    }

    // ------------------------------------------------------------------

    public Contato carregar(Long id) {
        Contato c = repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Contato", id));
        acesso.exigir(c.getUnidadeId());
        return c;
    }

    /** Copia os dados (usado no cadastro manual e na importacao). Valida categoria e e-mail antes de chamar. */
    void preencher(Contato c, CategoriaContato categoria, String nome, String email, String telefone,
            String organizacao, String cargo, String cidade, String uf, Long pessoaId, Map<String, String> extras) {
        if (categoria == null) {
            throw new NegocioException("CATEGORIA_OBRIGATORIA", "Escolha a categoria do contato.");
        }
        if (!categoria.getUnidadeId().equals(c.getUnidadeId())) {
            throw new NegocioException("CATEGORIA_INVALIDA", "A categoria escolhida não pertence a esta unidade.");
        }
        String nomeLimpo = limpar(nome, 200);
        if (nomeLimpo == null) {
            throw new NegocioException("NOME_OBRIGATORIO", "Informe o nome do contato.");
        }
        c.setCategoria(categoria);
        c.setNome(nomeLimpo);
        c.setEmail(email.trim());
        c.setEmailNormalizado(emailValido(email));
        c.setTelefone(limpar(telefone, 30));
        c.setOrganizacao(limpar(organizacao, 200));
        c.setCargo(limpar(cargo, 120));
        c.setCidade(limpar(cidade, 120));
        String ufLimpa = limpar(uf, 2);
        c.setUf(ufLimpa == null ? null : ufLimpa.toUpperCase());
        c.setPessoaId(pessoaId);
        if (extras != null) {
            c.setCamposExtras(json.writeValueAsString(validarExtras(extras)));
        }
    }

    /** Com o e-mail suprimido na unidade, o status vem da lista (descadastro/bounce). */
    void aplicarSupressao(Contato c) {
        supressaoRepository.findByUnidadeIdAndEmail(c.getUnidadeId(), c.getEmailNormalizado())
                .map(SupressaoEmail::getMotivo).ifPresent(m -> {
                    if (m == MotivoSupressao.BOUNCE) {
                        c.setStatus(StatusContato.BOUNCE);
                    } else if (m != MotivoSupressao.MANUAL) {
                        c.setStatus(StatusContato.DESCADASTRADO);
                        if (c.getDescadastradoEm() == null) {
                            c.setDescadastradoEm(LocalDateTime.now());
                        }
                    }
                });
    }

    public static Map<String, String> validarExtras(Map<String, String> extras) {
        Map<String, String> r = new LinkedHashMap<>();
        for (var e : extras.entrySet()) {
            String k = e.getKey() == null ? "" : e.getKey().trim();
            if (k.isEmpty()) {
                continue;
            }
            if (!CHAVE_EXTRA.matcher(k).matches() || RESERVADAS.contains(k)) {
                throw new NegocioException("CAMPO_EXTRA_INVALIDO", "Nome de campo extra inválido: \"" + k
                        + "\". Use letras, números e _ (começando por letra), sem repetir os campos padrão.");
            }
            String v = e.getValue() == null ? "" : e.getValue().trim();
            r.put(k, v.length() > 500 ? v.substring(0, 500) : v);
        }
        if (r.size() > MAX_CAMPOS_EXTRAS) {
            throw new NegocioException("CAMPOS_EXTRAS_DEMAIS", "Use no máximo " + MAX_CAMPOS_EXTRAS + " campos extras.");
        }
        return r;
    }

    /** Converte um nome de coluna em chave de campo extra (ex.: "Área de atuação" -> areaDeAtuacao). */
    public static String chaveExtra(String coluna) {
        String n = TextoUtils.normalizar(coluna == null ? "" : coluna);
        String[] partes = n.replaceAll("[^a-z0-9 ]", " ").trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : partes) {
            if (p.isEmpty()) {
                continue;
            }
            sb.append(sb.isEmpty() ? p : Character.toUpperCase(p.charAt(0)) + p.substring(1));
        }
        String k = sb.toString();
        if (k.isEmpty() || !Character.isLetter(k.charAt(0))) {
            k = "campo" + k;
        }
        k = k.length() > 40 ? k.substring(0, 40) : k;
        return RESERVADAS.contains(k) ? k + "Extra" : k;
    }

    Map<String, String> extras(Contato c) {
        return json.readValue(c.getCamposExtras() == null ? "{}" : c.getCamposExtras(),
                new TypeReference<LinkedHashMap<String, String>>() {
                });
    }

    static String emailValido(String email) {
        String e = EmailsMailing.normalizar(email);
        if (!EmailsMailing.valido(e)) {
            throw new NegocioException("EMAIL_INVALIDO", "E-mail inválido: " + (email == null ? "" : email.trim()));
        }
        return e;
    }

    static void exigirConsentimento(BaseLegalLgpd base, boolean registrado) {
        if (base == null) {
            throw new NegocioException("BASE_LEGAL_OBRIGATORIA", "Informe a base legal (LGPD) do contato.");
        }
        if (base == BaseLegalLgpd.CONSENTIMENTO && !registrado) {
            throw new NegocioException("CONSENTIMENTO_NECESSARIO",
                    "Com a base legal \"consentimento\", confirme que o consentimento foi registrado.");
        }
    }

    private static String limpar(String s, int max) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim().replaceAll("\\s+", " ");
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static Object nn(String s) {
        return s == null ? "" : s;
    }

    private static Specification<Contato> especificacao(Filtro f) {
        return (root, q, cb) -> {
            List<jakarta.persistence.criteria.Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("unidadeId"), f.unidadeId()));
            if (f.categoriaId() != null) {
                p.add(cb.equal(root.get("categoria").get("id"), f.categoriaId()));
            }
            if (f.status() != null) {
                p.add(cb.equal(root.get("status"), f.status()));
            }
            if (f.termo() != null && !f.termo().isBlank()) {
                String t = "%" + f.termo().trim().toLowerCase() + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("nome")), t), cb.like(root.get("emailNormalizado"), t),
                        cb.like(cb.lower(cb.coalesce(root.get("organizacao"), "")), t)));
            }
            return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }

    ContatoDTO toDto(Contato c, boolean suprimido) {
        CategoriaContato cat = c.getCategoria();
        return new ContatoDTO(c.getId(), c.getUnidadeId(), cat.getId(), cat.getNome(), cat.getCor(), c.getNome(),
                c.getEmail(), c.getTelefone(), c.getOrganizacao(), c.getCargo(), c.getCidade(), c.getUf(),
                c.getPessoaId(), extras(c), c.getStatus(), c.getBaseLegalLgpd(), c.getOrigem(), c.getConsentimentoEm(),
                c.getDescadastradoEm(), c.getMotivoDescadastro(), suprimido, c.getCriadoEm(), c.getAtualizadoEm());
    }

    static Set<String> emails(List<Contato> lista) {
        return lista.stream().map(Contato::getEmailNormalizado).collect(Collectors.toSet());
    }
}

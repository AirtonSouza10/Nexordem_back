package com.nexordem.hub.master;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.entidade.Empresa;
import com.nexordem.entidade.EmpresaSistema;
import com.nexordem.entidade.Sistema;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.enumerator.Perfil;
import com.nexordem.enumerator.SituacaoEmpresa;
import com.nexordem.enumerator.SituacaoLiberacao;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.hub.CadastrosPadraoEmpresa;
import com.nexordem.repository.EmpresaRepository;
import com.nexordem.repository.EmpresaSistemaRepository;
import com.nexordem.repository.SistemaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.service.AuditoriaService;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;

/**
 * Painel do administrador master: empresas, sistemas liberados para cada uma, administradores das empresas e
 * catalogo de sistemas. Tudo auditado (as acoes sobre uma empresa ficam na auditoria dela). Retirar um sistema
 * nunca apaga dados: so bloqueia o acesso.
 */
@Service
@RequiredArgsConstructor
public class MasterService {

    private final EmpresaRepository empresas;
    private final SistemaRepository sistemas;
    private final EmpresaSistemaRepository liberacoes;
    private final UsuarioRepository usuarios;
    private final UnidadeRepository unidades;
    private final CadastrosPadraoEmpresa cadastrosPadrao;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;

    // ------------------------------------------------------------------ empresas

    @Transactional(readOnly = true)
    public Page<MasterDTOs.EmpresaResumo> listar(String busca, SituacaoEmpresa situacao, Pageable pageable) {
        Specification<Empresa> spec = (r, q, cb) -> cb.conjunction();
        if (busca != null && !busca.isBlank()) {
            String termo = "%" + busca.trim().toLowerCase() + "%";
            String digitos = TextoUtils.digitosDeDocumento(busca);
            spec = spec.and((r, q, cb) -> cb.or(
                    cb.like(cb.lower(r.get("nome")), termo),
                    cb.like(cb.lower(r.get("nomeExibicao")), termo),
                    cb.like(r.get("slug"), termo),
                    digitos.isEmpty() ? cb.disjunction() : cb.like(r.get("cnpj"), "%" + digitos + "%")));
        }
        if (situacao != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("situacao"), situacao));
        }
        Pageable ordenado = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by("nomeExibicao", "id"));
        return empresas.findAll(spec, ordenado).map(e -> new MasterDTOs.EmpresaResumo(e.getId(), e.getNome(),
                e.getNomeExibicao(), e.getSlug(), e.getCnpj(), e.getSituacao(), usuarios.countByEmpresaId(e.getId()),
                unidades.countByEmpresaId(e.getId()),
                liberacoes.findByEmpresaComSistema(e.getId()).stream()
                        .filter(l -> l.isVigente(LocalDate.now())).map(l -> l.getSistema().getCodigo()).toList(),
                e.getCriadoEm()));
    }

    @Transactional(readOnly = true)
    public MasterDTOs.Empresa buscar(Long id) {
        return toDTO(carregar(id));
    }

    @Transactional
    public MasterDTOs.Empresa criar(MasterDTOs.EmpresaRequest dto) {
        Empresa e = new Empresa();
        preencher(e, dto);
        empresas.saveAndFlush(e);
        cadastrosPadrao.criar(e.getId());
        auditoria.registrarNaEmpresa(e.getId(), "Empresa", e.getId(), AcaoAuditoria.CRIACAO, null, resumo(e));
        return toDTO(e);
    }

    @Transactional
    public MasterDTOs.Empresa atualizar(Long id, MasterDTOs.EmpresaRequest dto) {
        Empresa e = carregar(id);
        Map<String, Object> antes = resumo(e);
        preencher(e, dto);
        empresas.saveAndFlush(e);
        auditoria.registrarNaEmpresa(id, "Empresa", id, AcaoAuditoria.EDICAO, antes, resumo(e));
        return toDTO(e);
    }

    /** Suspende (ninguem da empresa entra; os dados ficam) ou reativa. */
    @Transactional
    public MasterDTOs.Empresa alterarSituacao(Long id, SituacaoEmpresa situacao) {
        Empresa e = carregar(id);
        Map<String, Object> antes = resumo(e);
        e.setSituacao(situacao);
        empresas.saveAndFlush(e);
        auditoria.registrarNaEmpresa(id, "Empresa", id,
                situacao == SituacaoEmpresa.SUSPENSA ? AcaoAuditoria.INATIVACAO : AcaoAuditoria.EDICAO, antes,
                resumo(e));
        return toDTO(e);
    }

    // ------------------------------------------------------------------ sistemas da empresa

    /** Libera (ou volta a liberar) o sistema para a empresa, com vigencia opcional. */
    @Transactional
    public MasterDTOs.Empresa liberarSistema(Long empresaId, String codigo, MasterDTOs.LiberacaoRequest dto) {
        Empresa e = carregar(empresaId);
        Sistema s = sistemas.findByCodigo(codigo).orElseThrow(() -> new RecursoNaoEncontradoException("Sistema", codigo));
        LocalDate inicio = dto == null || dto.inicio() == null ? LocalDate.now() : dto.inicio();
        LocalDate fim = dto == null ? null : dto.fim();
        if (fim != null && fim.isBefore(inicio)) {
            throw new NegocioException("VIGENCIA_INVALIDA", "O fim da vigência deve ser no mesmo dia ou depois do início.");
        }
        EmpresaSistema l = liberacoes.findByEmpresaIdAndSistemaCodigo(empresaId, codigo).orElse(null);
        Map<String, Object> antes = l == null ? null : resumo(l);
        if (l == null) {
            l = new EmpresaSistema();
            l.setEmpresa(e);
            l.setSistema(s);
        }
        l.setInicio(inicio);
        l.setFim(fim);
        l.setSituacao(SituacaoLiberacao.ATIVA);
        liberacoes.saveAndFlush(l);
        auditoria.registrarNaEmpresa(empresaId, "EmpresaSistema", l.getId(),
                antes == null ? AcaoAuditoria.CRIACAO : AcaoAuditoria.EDICAO, antes, resumo(l));
        return toDTO(e);
    }

    /** Retira o sistema: o acesso para na hora, os dados continuam guardados. */
    @Transactional
    public MasterDTOs.Empresa retirarSistema(Long empresaId, String codigo) {
        Empresa e = carregar(empresaId);
        EmpresaSistema l = liberacoes.findByEmpresaIdAndSistemaCodigo(empresaId, codigo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Sistema da empresa", codigo));
        Map<String, Object> antes = resumo(l);
        l.setSituacao(SituacaoLiberacao.SUSPENSA);
        liberacoes.saveAndFlush(l);
        auditoria.registrarNaEmpresa(empresaId, "EmpresaSistema", l.getId(), AcaoAuditoria.INATIVACAO, antes,
                resumo(l));
        return toDTO(e);
    }

    // ------------------------------------------------------------------ administradores da empresa

    @Transactional
    public MasterDTOs.Administrador criarAdministrador(Long empresaId, MasterDTOs.AdministradorRequest dto) {
        Empresa e = carregar(empresaId);
        String email = dto.email().trim().toLowerCase();
        if (usuarios.existsByEmailIgnoreCase(email)) {
            throw new NegocioException("EMAIL_DUPLICADO", "Já existe um usuário com este e-mail.");
        }
        Usuario u = new Usuario();
        u.setEmpresa(e);
        u.setNome(dto.nome().trim());
        u.setEmail(email);
        u.setSenhaHash(passwordEncoder.encode(dto.senha()));
        u.setPerfil(Perfil.SUPER_ADMIN);
        u.setUnidades(Set.of());
        usuarios.saveAndFlush(u);
        MasterDTOs.Administrador r = toDTO(u);
        auditoria.registrarNaEmpresa(empresaId, "Usuario", u.getId(), AcaoAuditoria.CRIACAO, null, r);
        return r;
    }

    @Transactional
    public MasterDTOs.Administrador redefinirSenha(Long empresaId, Long usuarioId, String senha) {
        Usuario u = administrador(empresaId, usuarioId);
        u.setSenhaHash(passwordEncoder.encode(senha));
        usuarios.saveAndFlush(u);
        MasterDTOs.Administrador r = toDTO(u);
        auditoria.registrarNaEmpresa(empresaId, "Usuario", usuarioId, AcaoAuditoria.EDICAO, null,
                Map.of("acao", "senha-redefinida-pelo-master"));
        return r;
    }

    @Transactional
    public MasterDTOs.Administrador alterarAdministrador(Long empresaId, Long usuarioId, boolean ativo) {
        Usuario u = administrador(empresaId, usuarioId);
        MasterDTOs.Administrador antes = toDTO(u);
        u.setAtivo(ativo);
        usuarios.saveAndFlush(u);
        MasterDTOs.Administrador r = toDTO(u);
        auditoria.registrarNaEmpresa(empresaId, "Usuario", usuarioId,
                ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO, antes, r);
        return r;
    }

    // ------------------------------------------------------------------ catalogo de sistemas

    @Transactional(readOnly = true)
    public List<MasterDTOs.Sistema> sistemas() {
        return sistemas.findAllByOrderByOrdemAscNomeAsc().stream().map(this::toDTO).toList();
    }

    @Transactional
    public MasterDTOs.Sistema atualizarSistema(Long id, MasterDTOs.SistemaRequest dto) {
        Sistema s = sistemas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Sistema", id));
        MasterDTOs.Sistema antes = toDTO(s);
        s.setNome(dto.nome().trim());
        s.setDescricaoCurta(dto.descricaoCurta().trim());
        s.setDescricaoLonga(dto.descricaoLonga() == null || dto.descricaoLonga().isBlank() ? null : dto.descricaoLonga().trim());
        s.setIcone(dto.icone().trim());
        s.setCor(dto.cor().toUpperCase());
        s.setAtivo(dto.ativo());
        s.setNaLanding(dto.naLanding());
        s.setOrdem(dto.ordem());
        sistemas.saveAndFlush(s);
        MasterDTOs.Sistema depois = toDTO(s);
        auditoria.registrarNaEmpresa(null, "Sistema", id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    // ------------------------------------------------------------------ apoio

    private Empresa carregar(Long id) {
        return empresas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Empresa", id));
    }

    private Usuario administrador(Long empresaId, Long usuarioId) {
        return usuarios.findById(usuarioId)
                .filter(u -> u.getPapel() == PapelPlataforma.ADMIN_EMPRESA && u.getEmpresa() != null
                        && u.getEmpresa().getId().equals(empresaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Administrador", usuarioId));
    }

    private void preencher(Empresa e, MasterDTOs.EmpresaRequest dto) {
        String slug = dto.slug().trim();
        if (empresas.findBySlug(slug).filter(o -> !o.getId().equals(e.getId())).isPresent()) {
            throw new NegocioException("SLUG_DUPLICADO", "Já existe uma empresa com este identificador.");
        }
        String cnpj = dto.cnpj() == null ? "" : dto.cnpj().replaceAll("\\D", "");
        if (!cnpj.isEmpty() && cnpj.length() != 14) {
            throw new NegocioException("CNPJ_INVALIDO", "O CNPJ deve ter 14 dígitos.");
        }
        boolean cnpjEmUso = !cnpj.isEmpty() && empresas.findAll((r, q, cb) -> cb.equal(r.get("cnpj"), cnpj)).stream()
                .anyMatch(o -> !o.getId().equals(e.getId()));
        if (cnpjEmUso) {
            throw new NegocioException("CNPJ_DUPLICADO", "Já existe uma empresa com este CNPJ.");
        }
        e.setNome(dto.nome().trim());
        e.setNomeExibicao(dto.nomeExibicao().trim());
        e.setSlug(slug);
        e.setCnpj(cnpj.isEmpty() ? null : cnpj);
    }

    private MasterDTOs.Empresa toDTO(Empresa e) {
        Map<Long, EmpresaSistema> porSistema = new LinkedHashMap<>();
        liberacoes.findByEmpresaComSistema(e.getId()).forEach(l -> porSistema.put(l.getSistema().getId(), l));
        LocalDate hoje = LocalDate.now();
        List<MasterDTOs.Liberacao> lista = new ArrayList<>();
        for (Sistema s : sistemas.findAllByOrderByOrdemAscNomeAsc()) {
            EmpresaSistema l = porSistema.get(s.getId());
            lista.add(new MasterDTOs.Liberacao(s.getCodigo(), s.getNome(), s.getIcone(), s.getCor(), l != null,
                    l == null ? null : l.getSituacao(), l == null ? null : l.getInicio(), l == null ? null : l.getFim(),
                    l != null && l.isVigente(hoje)));
        }
        List<MasterDTOs.Administrador> admins = usuarios
                .findByEmpresaIdAndPapelOrderByNomeAsc(e.getId(), PapelPlataforma.ADMIN_EMPRESA).stream()
                .map(MasterService::toDTO).toList();
        return new MasterDTOs.Empresa(e.getId(), e.getNome(), e.getNomeExibicao(), e.getSlug(), e.getCnpj(),
                e.getSituacao(), usuarios.countByEmpresaId(e.getId()), unidades.countByEmpresaId(e.getId()), lista,
                admins, e.getCriadoEm());
    }

    private static MasterDTOs.Administrador toDTO(Usuario u) {
        return new MasterDTOs.Administrador(u.getId(), u.getNome(), u.getEmail(), u.isAtivo(), u.getCriadoEm());
    }

    private MasterDTOs.Sistema toDTO(Sistema s) {
        return new MasterDTOs.Sistema(s.getId(), s.getCodigo(), s.getNome(), s.getDescricaoCurta(),
                s.getDescricaoLonga(), s.getIcone(), s.getCor(), s.getRotaEntrada(), s.isAtivo(), s.isNaLanding(),
                s.getOrdem(), liberacoes.countBySistemaId(s.getId()));
    }

    private static Map<String, Object> resumo(Empresa e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nome", e.getNome());
        m.put("nomeExibicao", e.getNomeExibicao());
        m.put("slug", e.getSlug());
        m.put("cnpj", e.getCnpj());
        m.put("situacao", e.getSituacao());
        return m;
    }

    private static Map<String, Object> resumo(EmpresaSistema l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sistema", l.getSistema().getCodigo());
        m.put("inicio", l.getInicio());
        m.put("fim", l.getFim());
        m.put("situacao", l.getSituacao());
        return m;
    }
}

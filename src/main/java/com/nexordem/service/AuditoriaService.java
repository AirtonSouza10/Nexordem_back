package com.nexordem.service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.hub.EmpresaDaAcaoPublica;
import com.nexordem.entidade.Auditoria;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.dto.AuditoriaDTO;
import com.nexordem.dto.AuditoriaPlataformaDTO;
import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.repository.EmpresaRepository;
import com.nexordem.repository.AuditoriaRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.UsuarioLogadoUtil;

import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Registra criacoes, edicoes, inativacoes e aprovacoes. Grava DTOs de saida (nunca senhas).
 */
@Service
@RequiredArgsConstructor
public class AuditoriaService {

    private final AuditoriaRepository auditoriaRepository;
    private final ObjectMapper objectMapper;
    private final UsuarioRepository usuarioRepository;
    private final EmpresaRepository empresaRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(String entidade, Long entidadeId, AcaoAuditoria acao, Object antes, Object depois) {
        registrarComo(usuarioIdOuNulo(), entidade, entidadeId, acao, antes, depois);
    }

    /** Para tarefas em segundo plano (sem usuario logado na thread): informa quem pediu a operacao. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarComo(Long usuarioId, String entidade, Long entidadeId, AcaoAuditoria acao, Object antes,
            Object depois) {
        Auditoria a = new Auditoria();
        a.setUsuarioId(usuarioId);
        a.setEmpresaId(empresaDaAcao(usuarioId));
        a.setEntidade(entidade);
        a.setEntidadeId(entidadeId);
        a.setAcao(acao);
        a.setDadosAntes(json(antes));
        a.setDadosDepois(json(depois));
        auditoriaRepository.save(a);
    }

    /**
     * Acao do administrador master sobre uma empresa: fica na auditoria da propria empresa (nula para o catalogo de
     * sistemas, que nao e de nenhuma empresa).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarNaEmpresa(Long empresaId, String entidade, Long entidadeId, AcaoAuditoria acao, Object antes,
            Object depois) {
        Auditoria a = new Auditoria();
        a.setUsuarioId(usuarioIdOuNulo());
        a.setEmpresaId(empresaId);
        a.setEntidade(entidade);
        a.setEntidadeId(entidadeId);
        a.setAcao(acao);
        a.setDadosAntes(json(antes));
        a.setDadosDepois(json(depois));
        auditoriaRepository.save(a);
    }

    /** Consulta (administrador da empresa): so a auditoria da empresa dele, mais recentes primeiro. */
    @Transactional(readOnly = true)
    public Page<AuditoriaDTO> listar(String entidade, Long entidadeId, Long usuarioId, AcaoAuditoria acao,
            LocalDate de, LocalDate ate, Pageable pageable) {
        Long empresaId = empresaDoLogado();
        Specification<Auditoria> spec = (root, query, cb) -> cb.equal(root.get("empresaId"), empresaId);
        Page<Auditoria> pagina = buscar(spec.and(filtros(entidade, entidadeId, usuarioId, acao, de, ate)), pageable);
        Map<Long, Usuario> autores = autores(pagina);
        return pagina.map(a -> {
            Usuario u = a.getUsuarioId() == null ? null : autores.get(a.getUsuarioId());
            return new AuditoriaDTO(a.getId(), a.getDataHora(), a.getUsuarioId(), u == null ? null : u.getNome(),
                    a.getEntidade(), a.getEntidadeId(), a.getAcao(), arvore(a.getDadosAntes()),
                    arvore(a.getDadosDepois()));
        });
    }

    /**
     * Consulta do administrador master: so as acoes feitas por administradores (o master e os administradores das
     * empresas), de todas as empresas ou de uma. Acoes de usuarios comuns e de formularios publicos ficam de fora:
     * sao da empresa, e cada uma consulta as suas.
     */
    @Transactional(readOnly = true)
    public Page<AuditoriaPlataformaDTO> listarDosAdministradores(PapelPlataforma autor, Long empresaId,
            String entidade, AcaoAuditoria acao, LocalDate de, LocalDate ate, Pageable pageable) {
        if (autor == PapelPlataforma.MEMBRO) {
            throw new NegocioException("AUTOR_INVALIDO",
                    "A auditoria do painel master mostra só as ações dos administradores.");
        }
        List<PapelPlataforma> papeis = autor == null
                ? List.of(PapelPlataforma.ADMIN_MASTER, PapelPlataforma.ADMIN_EMPRESA)
                : List.of(autor);
        Specification<Auditoria> spec = (root, query, cb) -> {
            Subquery<Long> sub = query.subquery(Long.class);
            Root<Usuario> u = sub.from(Usuario.class);
            sub.select(u.get("id")).where(u.get("papel").in(papeis));
            return root.get("usuarioId").in(sub);
        };
        if (empresaId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("empresaId"), empresaId));
        }
        Page<Auditoria> pagina = buscar(spec.and(filtros(entidade, null, null, acao, de, ate)), pageable);
        Map<Long, Usuario> autores = autores(pagina);
        Set<Long> idsEmpresas = new HashSet<>();
        pagina.forEach(a -> {
            if (a.getEmpresaId() != null) {
                idsEmpresas.add(a.getEmpresaId());
            }
        });
        Map<Long, String> nomesEmpresas = new HashMap<>();
        empresaRepository.findAllById(idsEmpresas).forEach(e -> nomesEmpresas.put(e.getId(), e.getNomeExibicao()));
        return pagina.map(a -> {
            Usuario u = autores.get(a.getUsuarioId());
            return new AuditoriaPlataformaDTO(a.getId(), a.getDataHora(), a.getUsuarioId(),
                    u == null ? null : u.getNome(), u == null ? null : u.getPapel(), a.getEmpresaId(),
                    a.getEmpresaId() == null ? null : nomesEmpresas.get(a.getEmpresaId()), a.getEntidade(),
                    a.getEntidadeId(), a.getAcao(), arvore(a.getDadosAntes()), arvore(a.getDadosDepois()));
        });
    }

    private static Specification<Auditoria> filtros(String entidade, Long entidadeId, Long usuarioId,
            AcaoAuditoria acao, LocalDate de, LocalDate ate) {
        Specification<Auditoria> spec = (root, query, cb) -> cb.conjunction();
        if (entidade != null && !entidade.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("entidade"), entidade.trim()));
        }
        if (entidadeId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("entidadeId"), entidadeId));
        }
        if (usuarioId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("usuarioId"), usuarioId));
        }
        if (acao != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("acao"), acao));
        }
        if (de != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("dataHora"), de.atStartOfDay()));
        }
        if (ate != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("dataHora"), ate.plusDays(1).atStartOfDay()));
        }
        return spec;
    }

    private Page<Auditoria> buscar(Specification<Auditoria> spec, Pageable pageable) {
        Pageable ordenado = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "dataHora", "id"));
        return auditoriaRepository.findAll(spec, ordenado);
    }

    private Map<Long, Usuario> autores(Page<Auditoria> pagina) {
        Set<Long> ids = new HashSet<>();
        pagina.forEach(a -> {
            if (a.getUsuarioId() != null) {
                ids.add(a.getUsuarioId());
            }
        });
        Map<Long, Usuario> autores = new HashMap<>();
        usuarioRepository.findAllById(ids).forEach(u -> autores.put(u.getId(), u));
        return autores;
    }

    @Transactional(readOnly = true)
    public List<String> entidades() {
        return auditoriaRepository.findEntidades(empresaDoLogado());
    }

    /** Nomes de entidades de todas as empresas (filtro da auditoria do painel master). */
    @Transactional(readOnly = true)
    public List<String> todasAsEntidades() {
        return auditoriaRepository.findTodasEntidades();
    }

    /**
     * Empresa do registro: a do usuario que fez a acao; sem usuario (formularios e links publicos), a empresa
     * informada pelo fluxo publico. Nula nas acoes do administrador master.
     */
    private Long empresaDaAcao(Long usuarioId) {
        try {
            Usuario logado = UsuarioLogadoUtil.getUsuarioLogado();
            if (usuarioId != null && usuarioId.equals(logado.getId())) {
                return logado.getEmpresa() == null ? null : logado.getEmpresa().getId();
            }
        } catch (RuntimeException e) {
            // sem usuario logado nesta thread
        }
        if (usuarioId != null) {
            return usuarioRepository.findById(usuarioId).map(u -> u.getEmpresa() == null ? null : u.getEmpresa().getId())
                    .orElse(EmpresaDaAcaoPublica.atual());
        }
        return EmpresaDaAcaoPublica.atual();
    }

    private static Long empresaDoLogado() {
        Usuario u = UsuarioLogadoUtil.getUsuarioLogado();
        if (u.getEmpresa() == null) {
            throw new com.nexordem.exceptions.AcessoNegadoException("Somente usuários de uma empresa consultam a auditoria.");
        }
        return u.getEmpresa().getId();
    }

    private JsonNode arvore(String json) {
        return json == null ? null : objectMapper.readTree(json);
    }

    private String json(Object o) {
        return o == null ? null : objectMapper.writeValueAsString(o);
    }

    private Long usuarioIdOuNulo() {
        try {
            Usuario u = UsuarioLogadoUtil.getUsuarioLogado();
            return u.getId();
        } catch (RuntimeException e) {
            return null; // acoes publicas (ex.: formulario de inscricao)
        }
    }
}

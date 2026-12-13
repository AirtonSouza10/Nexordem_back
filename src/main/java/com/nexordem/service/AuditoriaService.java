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
import com.nexordem.repository.AuditoriaRepository;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.security.UsuarioLogadoUtil;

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
        Pageable ordenado = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "dataHora", "id"));
        Page<Auditoria> pagina = auditoriaRepository.findAll(spec, ordenado);

        Set<Long> ids = new HashSet<>();
        pagina.forEach(a -> {
            if (a.getUsuarioId() != null) {
                ids.add(a.getUsuarioId());
            }
        });
        Map<Long, String> nomes = new HashMap<>();
        usuarioRepository.findAllById(ids).forEach(u -> nomes.put(u.getId(), u.getNome()));

        return pagina.map(a -> new AuditoriaDTO(a.getId(), a.getDataHora(), a.getUsuarioId(),
                a.getUsuarioId() == null ? null : nomes.get(a.getUsuarioId()), a.getEntidade(), a.getEntidadeId(),
                a.getAcao(), arvore(a.getDadosAntes()), arvore(a.getDadosDepois())));
    }

    @Transactional(readOnly = true)
    public List<String> entidades() {
        return auditoriaRepository.findEntidades(empresaDoLogado());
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

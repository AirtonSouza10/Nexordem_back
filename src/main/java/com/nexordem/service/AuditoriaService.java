package com.nexordem.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.entidade.Auditoria;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.repository.AuditoriaRepository;
import com.nexordem.security.UsuarioLogadoUtil;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

/**
 * Registra criacoes, edicoes, inativacoes e aprovacoes. Grava DTOs de saida (nunca senhas).
 */
@Service
@RequiredArgsConstructor
public class AuditoriaService {

    private final AuditoriaRepository auditoriaRepository;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(String entidade, Long entidadeId, AcaoAuditoria acao, Object antes, Object depois) {
        Auditoria a = new Auditoria();
        a.setUsuarioId(usuarioIdOuNulo());
        a.setEntidade(entidade);
        a.setEntidadeId(entidadeId);
        a.setAcao(acao);
        a.setDadosAntes(json(antes));
        a.setDadosDepois(json(depois));
        auditoriaRepository.save(a);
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

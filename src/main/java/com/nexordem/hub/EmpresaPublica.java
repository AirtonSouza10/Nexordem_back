package com.nexordem.hub;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.nexordem.entidade.Empresa;
import com.nexordem.enumerator.SituacaoEmpresa;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.EmpresaRepository;

import lombok.RequiredArgsConstructor;

/**
 * Empresa das telas publicas (formularios, agenda, logotipos). Sem slug informado vale a empresa padrao
 * ({@code hub.empresa-padrao}, hoje a OAB/DF), para que as URLs publicas de antes do hub continuem iguais.
 */
@Component
@RequiredArgsConstructor
public class EmpresaPublica {

    private final EmpresaRepository empresas;

    @Value("${hub.empresa-padrao:oabdf}")
    private String slugPadrao;

    /** Id da empresa ativa com o slug informado (ou da padrao, sem slug). */
    public Long id(String slug) {
        String s = slug == null || slug.isBlank() ? slugPadrao : slug.trim().toLowerCase();
        Empresa e = empresas.findBySlug(s)
                .filter(x -> x.getSituacao() == SituacaoEmpresa.ATIVA)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empresa", s));
        return e.getId();
    }
}

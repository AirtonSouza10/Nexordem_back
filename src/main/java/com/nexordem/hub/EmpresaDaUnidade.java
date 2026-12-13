package com.nexordem.hub;

import org.springframework.stereotype.Component;

import com.nexordem.entidade.Empresa;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.EmpresaRepository;
import com.nexordem.repository.UnidadeRepository;

import lombok.RequiredArgsConstructor;

/**
 * Descobre a empresa dona de uma unidade por consulta (sem navegar por proxies que podem estar fora da sessao,
 * como evento.getUnidade().getEmpresa() em um evento carregado em outra transacao).
 */
@Component
@RequiredArgsConstructor
public class EmpresaDaUnidade {

    private final UnidadeRepository unidades;
    private final EmpresaRepository empresas;

    public Long id(Long unidadeId) {
        Long id = unidades.findEmpresaId(unidadeId);
        if (id == null) {
            throw new RecursoNaoEncontradoException("Unidade", unidadeId);
        }
        return id;
    }

    /** Referencia (sem carregar) a empresa da unidade, para gravar em cadastros novos. */
    public Empresa referencia(Long unidadeId) {
        return empresas.getReferenceById(id(unidadeId));
    }
}

package com.nexordem.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.nexordem.dto.ResultadoLoteDTO;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;

import lombok.RequiredArgsConstructor;

/** Aprovacao/rejeicao em lote: cada inscricao em sua propria transacao, para uma falha nao travar as demais. */
@Service
@RequiredArgsConstructor
public class LoteService {

    private final VinculoService vinculoService;
    private final TransactionTemplate transacao;

    public ResultadoLoteDTO aprovar(List<Long> ids) {
        return processar(ids, id -> vinculoService.aprovar(id, null));
    }

    public ResultadoLoteDTO rejeitar(List<Long> ids, String motivo) {
        return processar(ids, id -> vinculoService.rejeitar(id, motivo));
    }

    private ResultadoLoteDTO processar(List<Long> ids, Consumer<Long> acao) {
        List<Long> ok = new ArrayList<>();
        List<ResultadoLoteDTO.Falha> falhas = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            try {
                transacao.executeWithoutResult(status -> acao.accept(id));
                ok.add(id);
            } catch (NegocioException e) {
                falhas.add(new ResultadoLoteDTO.Falha(id, e.getCodigo(), e.getMessage()));
            } catch (RecursoNaoEncontradoException e) {
                falhas.add(new ResultadoLoteDTO.Falha(id, "NAO_ENCONTRADO", e.getMessage()));
            } catch (AcessoNegadoException e) {
                falhas.add(new ResultadoLoteDTO.Falha(id, "ACESSO_NEGADO", e.getMessage()));
            }
        }
        return new ResultadoLoteDTO(ok, falhas);
    }
}

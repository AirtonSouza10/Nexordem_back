package com.nexordem.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.ContagemComissaoDTO;
import com.nexordem.dto.DashboardDTO;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Unidade;
import com.nexordem.enumerator.StatusDiretoria;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.ComissaoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.security.EscopoUnidadeService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final UnidadeRepository unidadeRepository;
    private final ComissaoRepository comissaoRepository;
    private final VinculoComissaoRepository vinculoRepository;
    private final ComissaoService comissaoService;
    private final EscopoUnidadeService escopo;

    @Transactional(readOnly = true)
    public DashboardDTO unidade(Long unidadeId) {
        escopo.verificarAcesso(unidadeId);
        Unidade unidade = unidadeRepository.findById(unidadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));
        List<Comissao> comissoes = comissaoRepository.findByUnidadeIdAndAtivoTrueOrderByNomeAsc(unidadeId);
        Map<Long, ContagemComissaoDTO> contagens = comissaoService.contar(comissoes.stream().map(Comissao::getId).toList());

        List<DashboardDTO.LinhaComissao> linhas = comissoes.stream()
                .map(c -> new DashboardDTO.LinhaComissao(c.getId(), c.getNome(), c.getStatusDiretoria(),
                        contagens.getOrDefault(c.getId(), ContagemComissaoDTO.VAZIA)))
                .toList();

        long[] t = new long[8];
        for (DashboardDTO.LinhaComissao l : linhas) {
            ContagemComissaoDTO c = l.contagem();
            t[0] += c.cargosDiretoriaPreenchidos();
            t[1] += c.cargosDiretoriaVagos();
            t[2] += c.totalAdvogados();
            t[3] += c.membrosSemCargo();
            t[4] += c.estudantesEOuvintes();
            t[5] += c.totalGeral();
            t[6] += c.pendentes();
        }
        List<DashboardDTO.PessoasPorTipo> porTipo = vinculoRepository.contarPessoasPorTipo(unidadeId).stream()
                .map(r -> new DashboardDTO.PessoasPorTipo((String) r[0], (String) r[1], (Long) r[2]))
                .toList();
        long unicas = porTipo.stream().mapToLong(DashboardDTO.PessoasPorTipo::quantidade).sum();

        DashboardDTO.Totais totais = new DashboardDTO.Totais(linhas.size(),
                contar(linhas, StatusDiretoria.OK), contar(linhas, StatusDiretoria.FALTA_INTEGRANTES),
                contar(linhas, StatusDiretoria.SEM_CONTATO), t[0], t[1], t[2], t[3], t[4], t[5], t[6], unicas);
        return new DashboardDTO(unidade.getId(), unidade.getNome(), totais, linhas, porTipo);
    }

    private static long contar(List<DashboardDTO.LinhaComissao> linhas, StatusDiretoria status) {
        return linhas.stream().filter(l -> l.statusDiretoria() == status).count();
    }
}

package com.nexordem.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.nexordem.dto.VinculoRequestDTO;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.VinculoComissao;
import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.entidade.TipoPessoa;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.mapper.PessoaMapper;
import com.nexordem.repository.UsuarioRepository;
import com.nexordem.repository.VinculoComissaoRepository;

@ExtendWith(MockitoExtension.class)
class VinculoServiceTest {

    @Mock
    private VinculoComissaoRepository vinculoRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private ComissaoService comissaoService;
    @Mock
    private PessoaService pessoaService;
    @Mock
    private PessoaMapper mapper;
    @Mock
    private AuditoriaService auditoria;

    @InjectMocks
    private VinculoService service;

    private Comissao comissao;
    private Pessoa advogado;

    @BeforeEach
    void preparar() {
        comissao = new Comissao();
        comissao.setId(1L);
        comissao.setAtivo(true);
        advogado = new Pessoa();
        advogado.setId(10L);
        advogado.setTipo(TipoPessoa.novo("ADVOGADO", "Advogado(a)", Cargo.MEMBRO, true));
        advogado.setOabNumero("12345");
        advogado.setAtivo(true);
    }

    @Test
    void naoPermiteSegundoPresidenteAprovado() {
        when(comissaoService.carregarComAcesso(1L)).thenReturn(comissao);
        when(pessoaService.carregar(10L)).thenReturn(advogado);
        when(vinculoRepository.findByPessoaIdAndComissaoId(10L, 1L)).thenReturn(Optional.empty());
        when(vinculoRepository.existsByComissaoIdAndCargoAndStatus(1L, Cargo.PRESIDENTE, StatusVinculo.APROVADO))
                .thenReturn(true);

        assertThatThrownBy(() -> service.adicionar(1L, new VinculoRequestDTO(10L, Cargo.PRESIDENTE, null, null)))
                .isInstanceOf(NegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "CARGO_OCUPADO");
        verify(vinculoRepository, never()).saveAndFlush(any());
    }

    @Test
    void naoPermiteMesmaPessoaDuasVezesNaComissao() {
        VinculoComissao existente = new VinculoComissao();
        existente.setStatus(StatusVinculo.PENDENTE);
        when(comissaoService.carregarComAcesso(1L)).thenReturn(comissao);
        when(pessoaService.carregar(10L)).thenReturn(advogado);
        when(vinculoRepository.findByPessoaIdAndComissaoId(10L, 1L)).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> service.adicionar(1L, new VinculoRequestDTO(10L, Cargo.MEMBRO, null, null)))
                .hasFieldOrPropertyWithValue("codigo", "PESSOA_JA_NA_COMISSAO");
    }

    @Test
    void estudanteNaoPodeSerMembro() {
        Pessoa estudante = new Pessoa();
        estudante.setId(11L);
        estudante.setTipo(TipoPessoa.novo("ESTUDANTE", "Estudante", Cargo.ESTUDANTE, false));
        estudante.setAtivo(true);
        when(comissaoService.carregarComAcesso(1L)).thenReturn(comissao);
        when(pessoaService.carregar(11L)).thenReturn(estudante);

        assertThatThrownBy(() -> service.adicionar(1L, new VinculoRequestDTO(11L, Cargo.MEMBRO, null, null)))
                .hasFieldOrPropertyWithValue("codigo", "CARGO_INCOMPATIVEL");
    }

    @Test
    void naoAdicionaEmComissaoInativa() {
        comissao.setAtivo(false);
        when(comissaoService.carregarComAcesso(1L)).thenReturn(comissao);

        assertThatThrownBy(() -> service.adicionar(1L, new VinculoRequestDTO(10L, Cargo.MEMBRO, null, null)))
                .hasFieldOrPropertyWithValue("codigo", "COMISSAO_INATIVA");
    }
}

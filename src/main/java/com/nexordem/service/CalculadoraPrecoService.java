package com.nexordem.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.dto.ResultadoPrecoDTO;
import com.nexordem.dto.SimulacaoPrecoRequestDTO;
import com.nexordem.entidade.CategoriaParticipante;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Evento;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.RegraDesconto;
import com.nexordem.enumerator.StatusInscricao;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.preco.CalculadoraPreco;
import com.nexordem.preco.CalculadoraPreco.Contexto;
import com.nexordem.preco.CalculadoraPreco.Participante;
import com.nexordem.preco.CalculadoraPreco.Resultado;
import com.nexordem.repository.CategoriaParticipanteRepository;
import com.nexordem.repository.ComissaoRepository;
import com.nexordem.repository.InscricaoEventoRepository;
import com.nexordem.repository.LoteIngressoRepository;
import com.nexordem.repository.PessoaRepository;
import com.nexordem.repository.RegraDescontoRepository;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.security.EventoAcessoService;
import com.nexordem.utils.CpfUtils;

import lombok.RequiredArgsConstructor;

/** Monta o contexto (lotes, regras, comissoes da pessoa) e chama o motor puro {@link CalculadoraPreco}. */
@Service
@RequiredArgsConstructor
public class CalculadoraPrecoService {

    private final LoteIngressoRepository loteRepository;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final RegraDescontoRepository regraRepository;
    private final VinculoComissaoRepository vinculoRepository;
    private final CategoriaParticipanteRepository categoriaRepository;
    private final ComissaoRepository comissaoRepository;
    private final InscricaoEventoRepository inscricaoRepository;
    private final PessoaRepository pessoaRepository;
    private final EventoAcessoService acesso;

    /** Preco para uma pessoa real (usado na inscricao). Pessoa nula = cadastro novo, sem comissoes. */
    @Transactional(readOnly = true)
    public Resultado calcular(Evento evento, Pessoa pessoa, String cpf, CategoriaParticipante categoria, String cupom,
            LocalDateTime data) {
        Set<Long> comissoes = pessoa == null || pessoa.getId() == null ? Set.of()
                : vinculoRepository.findComissoesAprovadasNaUnidade(pessoa.getId(), evento.getUnidade().getId());
        return calcular(evento, categoria, cpf, comissoes, cupom, data);
    }

    /** Simulacao do painel "Ingressos e descontos". */
    @Transactional(readOnly = true)
    public ResultadoPrecoDTO simular(Evento evento, SimulacaoPrecoRequestDTO dto) {
        acesso.exigirOrganizacao(evento);
        CategoriaParticipante categoria = categoriaRepository
                .findByIdAndEmpresaId(dto.categoriaId(), empresaDaUnidade.id(evento.getUnidade().getId()))
                .orElseThrow(() -> new NegocioException("CATEGORIA_INVALIDA", "Categoria inválida."));
        Set<Long> comissoes = new HashSet<>();
        if (dto.comissaoId() != null) {
            Comissao c = comissaoRepository.findById(dto.comissaoId())
                    .filter(x -> x.getUnidade().getId().equals(evento.getUnidade().getId()))
                    .orElseThrow(() -> new NegocioException("COMISSAO_INVALIDA",
                            "A comissão precisa ser da mesma unidade do evento."));
            comissoes.add(c.getId());
        }
        String cpf = dto.cpf() == null || dto.cpf().isBlank() ? null : CpfUtils.normalizar(dto.cpf());
        LocalDateTime data = dto.dataReferencia() == null ? LocalDateTime.now() : dto.dataReferencia();
        return toDTO(calcular(evento, categoria, cpf, comissoes, dto.cupom(), data));
    }

    /** Simulacao do formulario publico (sem login): usa as comissoes da pessoa, se o CPF ja tem cadastro. */
    @Transactional(readOnly = true)
    public ResultadoPrecoDTO simularPublico(Evento evento, CategoriaParticipante categoria, String cpf, String cupom) {
        String doc = cpf == null || cpf.isBlank() ? null : CpfUtils.normalizar(cpf);
        Pessoa pessoa = doc == null || !CpfUtils.isValido(doc) ? null : pessoaRepository
                .findByEmpresaIdAndCpf(empresaDaUnidade.id(evento.getUnidade().getId()), doc).orElse(null);
        return toDTO(calcular(evento, pessoa, doc, categoria, cupom, LocalDateTime.now()));
    }

    /** Inscricoes que ocupam vaga (confirmadas ou pendentes) por lote, para o limite de quantidade. */
    @Transactional(readOnly = true)
    public Map<Long, Long> vendidosPorLote(Long eventoId) {
        Map<Long, Long> mapa = new HashMap<>();
        for (Object[] linha : inscricaoRepository.contarPorLote(eventoId, StatusInscricao.OCUPAM_VAGA)) {
            mapa.put((Long) linha[0], (Long) linha[1]);
        }
        return mapa;
    }

    // ------------------------------------------------------------------

    private Resultado calcular(Evento evento, CategoriaParticipante categoria, String cpf, Set<Long> comissoes,
            String cupom, LocalDateTime data) {
        Map<Long, Long> vendidos = vendidosPorLote(evento.getId());
        List<CalculadoraPreco.Lote> lotes = loteRepository.findByEventoIdOrderByOrdemAscInicioVigenciaAscIdAsc(
                evento.getId()).stream()
                .map(l -> new CalculadoraPreco.Lote(l.getId(), l.getNome(), l.getValor(), l.getInicioVigencia(),
                        l.getFimVigencia(), l.getQuantidadeMaxima(), vendidos.getOrDefault(l.getId(), 0L).intValue(),
                        l.getOrdem()))
                .toList();
        List<CalculadoraPreco.Regra> regras = regraRepository.listarDoEvento(evento.getId()).stream()
                .map(CalculadoraPrecoService::paraMotor).toList();
        Participante participante = new Participante(categoria.getId(), categoria.isExigeComprovante(), cpf,
                comissoes, cupom);
        try {
            return CalculadoraPreco.calcular(new Contexto(evento.isGratuito(), evento.getValorBase(), lotes, regras,
                    participante, data));
        } catch (CalculadoraPreco.SemPrecoException e) {
            throw new NegocioException("SEM_LOTE_VIGENTE", e.getMessage());
        }
    }

    static CalculadoraPreco.Regra paraMotor(RegraDesconto r) {
        return new CalculadoraPreco.Regra(r.getId(), r.getNome(), r.getTipo(), r.getValor(), r.getCriterio(),
                r.getCategoria() == null ? null : r.getCategoria().getId(), r.getCodigoCupom(),
                r.getComissao() == null ? null : r.getComissao().getId(), r.getLimiteUsos(), r.getUsosRealizados(),
                r.getInicioVigencia(), r.getFimVigencia(), r.isExigeComprovante(), r.isCumulativa(),
                r.getPrioridade(), r.isAtivo(), Set.copyOf(r.getCpfs()));
    }

    public static ResultadoPrecoDTO toDTO(Resultado r) {
        return new ResultadoPrecoDTO(r.valorBase(), r.loteId(), r.loteNome(),
                r.descontos().stream().map(d -> new ResultadoPrecoDTO.Desconto(d.regraId(), d.nome(), d.tipo(),
                        d.valorRegra(), d.valorDesconto())).toList(),
                r.valorDesconto(), r.valorFinal(), r.isento(), r.exigeComprovante(), r.cupomInvalido());
    }
}

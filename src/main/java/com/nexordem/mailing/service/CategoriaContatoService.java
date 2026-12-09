package com.nexordem.mailing.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.CategoriaContatoDTO;
import com.nexordem.mailing.dto.CategoriaContatoRequestDTO;
import com.nexordem.mailing.entidade.CategoriaContato;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.repository.CategoriaContatoRepository;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.service.AuditoriaService;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;

/** Categorias de contato (areas de interesse) por unidade. */
@Service
@RequiredArgsConstructor
public class CategoriaContatoService {

    static final String ENTIDADE = "CategoriaContato";
    public static final String COR_PADRAO = "#12A594";

    private final CategoriaContatoRepository repository;
    private final ContatoRepository contatos;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<CategoriaContatoDTO> listar(Long unidadeId) {
        acesso.exigir(unidadeId);
        Map<Long, long[]> contagem = contagem(unidadeId);
        return repository.findByUnidadeIdOrderByNomeAsc(unidadeId).stream()
                .map(c -> toDto(c, contagem.getOrDefault(c.getId(), new long[2]))).toList();
    }

    @Transactional(readOnly = true)
    public CategoriaContatoDTO buscar(Long id) {
        CategoriaContato c = carregar(id);
        return toDto(c, contagem(c.getUnidadeId()).getOrDefault(id, new long[2]));
    }

    @Transactional
    public CategoriaContatoDTO criar(CategoriaContatoRequestDTO dto) {
        acesso.exigir(dto.unidadeId());
        CategoriaContato c = nova(dto.unidadeId(), dto.nome(), dto.descricao(), dto.cor());
        if (dto.ativo() != null) {
            c.setAtivo(dto.ativo());
        }
        repository.saveAndFlush(c);
        CategoriaContatoDTO resposta = toDto(c, new long[2]);
        auditoria.registrar(ENTIDADE, c.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    /** Cria (validando o nome) sem auditar: usado tambem pela importacao. */
    CategoriaContato nova(Long unidadeId, String nome, String descricao, String cor) {
        String limpo = limpar(nome);
        String normal = normalizar(limpo);
        if (repository.existsByUnidadeIdAndNomeNormalizado(unidadeId, normal)) {
            throw new NegocioException("CATEGORIA_DUPLICADA", "Já existe uma categoria com este nome nesta unidade.");
        }
        CategoriaContato c = new CategoriaContato();
        c.setUnidadeId(unidadeId);
        c.setNome(limpo);
        c.setNomeNormalizado(normal);
        c.setDescricao(vazioParaNulo(descricao));
        c.setCor(cor == null || cor.isBlank() ? COR_PADRAO : cor.toUpperCase());
        return repository.save(c);
    }

    @Transactional
    public CategoriaContatoDTO atualizar(Long id, CategoriaContatoRequestDTO dto) {
        CategoriaContato c = carregar(id);
        if (!c.getUnidadeId().equals(dto.unidadeId())) {
            throw new NegocioException("UNIDADE_IMUTAVEL", "A categoria não pode mudar de unidade.");
        }
        String limpo = limpar(dto.nome());
        String normal = normalizar(limpo);
        if (repository.existsByUnidadeIdAndNomeNormalizadoAndIdNot(c.getUnidadeId(), normal, id)) {
            throw new NegocioException("CATEGORIA_DUPLICADA", "Já existe uma categoria com este nome nesta unidade.");
        }
        CategoriaContatoDTO antes = buscar(id);
        c.setNome(limpo);
        c.setNomeNormalizado(normal);
        c.setDescricao(vazioParaNulo(dto.descricao()));
        if (dto.cor() != null && !dto.cor().isBlank()) {
            c.setCor(dto.cor().toUpperCase());
        }
        if (dto.ativo() != null) {
            c.setAtivo(dto.ativo());
        }
        repository.saveAndFlush(c);
        CategoriaContatoDTO depois = buscar(id);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    /** Move todos os contatos de uma categoria para outra da mesma unidade. */
    @Transactional
    public int moverContatos(Long origemId, Long destinoId) {
        CategoriaContato origem = carregar(origemId);
        CategoriaContato destino = destinoDaUnidade(destinoId, origem.getUnidadeId());
        if (origem.getId().equals(destino.getId())) {
            throw new NegocioException("MESMA_CATEGORIA", "Escolha uma categoria de destino diferente.");
        }
        int movidos = contatos.moverTodos(origemId, destinoId);
        auditoria.registrar(ENTIDADE, origemId, AcaoAuditoria.EDICAO, null,
                Map.of("contatosMovidosPara", destinoId, "quantidade", movidos));
        return movidos;
    }

    /** Exclui a categoria. Se tiver contatos, exige a categoria de destino para move-los. */
    @Transactional
    public void excluir(Long id, Long moverPara) {
        CategoriaContato c = carregar(id);
        long qtd = contatos.countByCategoriaId(id);
        if (qtd > 0) {
            if (moverPara == null) {
                throw new NegocioException("CATEGORIA_COM_CONTATOS",
                        "Esta categoria tem " + qtd + " contato(s). Escolha a categoria para onde eles vão.");
            }
            moverContatos(id, moverPara);
        }
        CategoriaContatoDTO antes = toDto(c, new long[] { 0, qtd });
        repository.delete(c);
        repository.flush();
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EXCLUSAO, antes, null);
    }

    // ------------------------------------------------------------------

    public CategoriaContato carregar(Long id) {
        CategoriaContato c = repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Categoria de contato", id));
        acesso.exigir(c.getUnidadeId());
        return c;
    }

    /** Categoria que precisa ser da unidade (para mover ou cadastrar contato). */
    public CategoriaContato destinoDaUnidade(Long categoriaId, Long unidadeId) {
        if (categoriaId == null) {
            throw new NegocioException("CATEGORIA_OBRIGATORIA", "Escolha a categoria do contato.");
        }
        return repository.findById(categoriaId).filter(c -> c.getUnidadeId().equals(unidadeId))
                .orElseThrow(() -> new NegocioException("CATEGORIA_INVALIDA",
                        "A categoria escolhida não pertence a esta unidade."));
    }

    public static String normalizar(String nome) {
        String n = TextoUtils.normalizar(nome);
        return n == null ? "" : n;
    }

    private static String limpar(String nome) {
        String n = nome == null ? "" : nome.trim().replaceAll("\\s+", " ");
        if (n.isEmpty()) {
            throw new NegocioException("NOME_OBRIGATORIO", "Informe o nome da categoria.");
        }
        if (n.length() > 80) {
            throw new NegocioException("NOME_LONGO", "O nome da categoria deve ter até 80 caracteres.");
        }
        return n;
    }

    private static String vazioParaNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** categoriaId -> [ativos, total] */
    private Map<Long, long[]> contagem(Long unidadeId) {
        Map<Long, long[]> mapa = new HashMap<>();
        for (Object[] r : repository.contarPorCategoriaEStatus(unidadeId)) {
            long[] v = mapa.computeIfAbsent((Long) r[0], k -> new long[2]);
            long n = (Long) r[2];
            if (r[1] == StatusContato.ATIVO) {
                v[0] += n;
            }
            v[1] += n;
        }
        return mapa;
    }

    private static CategoriaContatoDTO toDto(CategoriaContato c, long[] contagem) {
        return new CategoriaContatoDTO(c.getId(), c.getUnidadeId(), c.getNome(), c.getDescricao(), c.getCor(),
                c.isAtivo(), contagem[0], contagem[1]);
    }
}

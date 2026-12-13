package com.nexordem.service;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.PessoaRequestDTO;
import com.nexordem.dto.PessoaResponseDTO;
import com.nexordem.dto.PessoaResumoDTO;
import com.nexordem.dto.PessoaVinculoDTO;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.VinculoComissao;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.entidade.TipoPessoa;
import com.nexordem.exceptions.AcessoNegadoException;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mapper.PessoaMapper;
import com.nexordem.repository.PessoaRepository;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.utils.CpfUtils;
import com.nexordem.utils.TextoUtils;

import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;

/**
 * Cadastro de pessoas. O cadastro e unico (CPF/OAB nao se repetem), mas o gestor so enxerga
 * pessoas vinculadas as comissoes das suas unidades ou ainda sem nenhum vinculo.
 */
@Service
@RequiredArgsConstructor
public class PessoaService {

    private static final String ENTIDADE = "Pessoa";
    private static final Set<StatusVinculo> ENCERRADOS = EnumSet.of(StatusVinculo.INATIVO, StatusVinculo.REJEITADO);

    private final PessoaRepository pessoaRepository;
    private final VinculoComissaoRepository vinculoRepository;
    private final PessoaMapper pessoaMapper;
    private final EscopoUnidadeService escopo;
    private final AuditoriaService auditoria;
    private final TipoPessoaService tipos;

    @Transactional(readOnly = true)
    public Page<PessoaResumoDTO> listar(String termo, String tipo, Boolean ativo, Long unidadeId, Pageable pageable) {
        Long empresaId = escopo.exigirEmpresaId();
        Specification<Pessoa> spec = (root, query, cb) -> cb.equal(root.get("empresa").get("id"), empresaId);
        if (termo != null && !termo.isBlank()) {
            String t = termo.trim().toLowerCase();
            String digitos = TextoUtils.digitosDeDocumento(t);
            spec = spec.and((root, query, cb) -> {
                var porNome = cb.like(cb.lower(root.get("nomeCompleto")), "%" + t + "%");
                if (digitos.isEmpty()) {
                    return porNome;
                }
                return cb.or(porNome, cb.like(root.get("cpf"), "%" + digitos + "%"),
                        cb.equal(root.get("oabNumero"), digitos));
            });
        }
        if (tipo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("tipo").get("codigo"), tipo));
        }
        if (ativo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("ativo"), ativo));
        }
        if (unidadeId != null) {
            escopo.verificarAcesso(unidadeId);
            spec = spec.and((root, query, cb) -> {
                Subquery<Long> sq = query.subquery(Long.class);
                Root<VinculoComissao> v = sq.from(VinculoComissao.class);
                sq.select(v.get("id")).where(cb.equal(v.get("pessoa"), root),
                        cb.equal(v.get("comissao").get("unidade").get("id"), unidadeId));
                return cb.exists(sq);
            });
        }
        var permitidas = escopo.unidadesPermitidas();
        if (permitidas.isPresent()) {
            Set<Long> ids = permitidas.get();
            spec = spec.and((root, query, cb) -> {
                Subquery<Long> noEscopo = query.subquery(Long.class);
                Root<VinculoComissao> v = noEscopo.from(VinculoComissao.class);
                noEscopo.select(v.get("id")).where(cb.equal(v.get("pessoa"), root),
                        ids.isEmpty() ? cb.disjunction() : v.get("comissao").get("unidade").get("id").in(ids));

                Subquery<Long> qualquer = query.subquery(Long.class);
                Root<VinculoComissao> v2 = qualquer.from(VinculoComissao.class);
                qualquer.select(v2.get("id")).where(cb.equal(v2.get("pessoa"), root));

                return cb.or(cb.exists(noEscopo), cb.not(cb.exists(qualquer)));
            });
        }
        return pessoaRepository.findAll(spec, pageable).map(pessoaMapper::toResumo);
    }

    /** Busca exata por CPF ou OAB em todo o cadastro (para evitar duplicidade e vincular quem ja existe). */
    @Transactional(readOnly = true)
    public Optional<PessoaResumoDTO> buscarPorDocumento(String cpf, String oabNumero, String oabUf) {
        String c = CpfUtils.normalizar(cpf);
        if (c != null) {
            return pessoaRepository.findByEmpresaIdAndCpf(escopo.exigirEmpresaId(), c).map(pessoaMapper::toResumo);
        }
        if (oabNumero != null && !oabNumero.isBlank()) {
            return pessoaRepository.findByEmpresaIdAndOabNumeroAndOabUf(escopo.exigirEmpresaId(), oabNumero.trim(),
                    uf(oabUf)).map(pessoaMapper::toResumo);
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public PessoaResponseDTO buscar(Long id) {
        Pessoa pessoa = carregar(id);
        verificarAcesso(pessoa);
        return pessoaMapper.toResponse(pessoa);
    }

    @Transactional(readOnly = true)
    public List<PessoaVinculoDTO> vinculos(Long id) {
        Pessoa pessoa = carregar(id);
        verificarAcesso(pessoa);
        var permitidas = escopo.unidadesPermitidas();
        return vinculoRepository.findByPessoaComComissao(id).stream()
                .filter(v -> permitidas.map(ids -> ids.contains(v.getComissao().getUnidade().getId())).orElse(true))
                .map(pessoaMapper::toPessoaVinculo)
                .toList();
    }

    @Transactional
    public PessoaResponseDTO criar(PessoaRequestDTO dto) {
        Pessoa pessoa = new Pessoa();
        pessoa.setEmpresa(escopo.usuarioLogado().getEmpresa());
        escopo.exigirEmpresaId();
        preencherEValidar(pessoa, dto, true);
        pessoaRepository.save(pessoa);
        PessoaResponseDTO resposta = pessoaMapper.toResponse(pessoa);
        auditoria.registrar(ENTIDADE, pessoa.getId(), AcaoAuditoria.CRIACAO, null, resposta);
        return resposta;
    }

    @Transactional
    public PessoaResponseDTO atualizar(Long id, PessoaRequestDTO dto) {
        Pessoa pessoa = carregar(id);
        verificarAcesso(pessoa);
        PessoaResponseDTO antes = pessoaMapper.toResponse(pessoa);
        TipoPessoa tipoAntes = pessoa.getTipo();
        boolean tinhaOab = pessoa.getOabNumero() != null;
        preencherEValidar(pessoa, dto, temDocumento(pessoa));

        // os vinculos ativos precisam continuar compativeis com o novo tipo/OAB
        // (cadastros importados sem OAB so sao cobrados quando o tipo muda ou a OAB e removida)
        if (!tipoAntes.getId().equals(pessoa.getTipo().getId()) || (tinhaOab && pessoa.getOabNumero() == null)) {
            vinculoRepository.findByPessoaComComissao(id).stream()
                    .filter(v -> !ENCERRADOS.contains(v.getStatus()))
                    .forEach(v -> RegrasCargo.validar(pessoa, v.getCargo()));
        }

        pessoaRepository.saveAndFlush(pessoa);
        PessoaResponseDTO depois = pessoaMapper.toResponse(pessoa);
        auditoria.registrar(ENTIDADE, id, AcaoAuditoria.EDICAO, antes, depois);
        return depois;
    }

    @Transactional
    public PessoaResponseDTO alterarStatus(Long id, boolean ativo) {
        Pessoa pessoa = carregar(id);
        verificarAcesso(pessoa);
        if (!ativo && vinculoRepository.existsByPessoaIdAndStatusNotIn(id, ENCERRADOS)) {
            throw new NegocioException("PESSOA_COM_VINCULOS",
                    "Remova a pessoa das comissões antes de inativar o cadastro.");
        }
        PessoaResponseDTO antes = pessoaMapper.toResponse(pessoa);
        pessoa.setAtivo(ativo);
        pessoaRepository.saveAndFlush(pessoa);
        PessoaResponseDTO depois = pessoaMapper.toResponse(pessoa);
        auditoria.registrar(ENTIDADE, id, ativo ? AcaoAuditoria.EDICAO : AcaoAuditoria.INATIVACAO, antes, depois);
        return depois;
    }

    // ------------------------------------------------------------------

    Pessoa carregar(Long id) {
        // pessoa de outra empresa responde como inexistente
        return pessoaRepository.findByIdAndEmpresaId(id, escopo.exigirEmpresaId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pessoa", id));
    }

    /** Gestor acessa pessoas sem vinculo ou vinculadas a alguma unidade do seu escopo. */
    void verificarAcesso(Pessoa pessoa) {
        var permitidas = escopo.unidadesPermitidas();
        if (permitidas.isEmpty()) {
            return;
        }
        Set<Long> unidadesDaPessoa = vinculoRepository.findUnidadesDaPessoa(pessoa.getId());
        if (!unidadesDaPessoa.isEmpty() && unidadesDaPessoa.stream().noneMatch(permitidas.get()::contains)) {
            throw new AcessoNegadoException("Você não tem acesso a esta pessoa.");
        }
    }

    private static boolean temDocumento(Pessoa pessoa) {
        return pessoa.getCpf() != null || (pessoa.getTipo().exigeOab() && pessoa.getOabNumero() != null);
    }

    /**
     * @param exigirDocumento falso apenas para cadastros antigos (importados) que ja estavam sem documento:
     *                        podem ser editados sem informar CPF/OAB, mas novos cadastros sempre exigem.
     */
    private void preencherEValidar(Pessoa pessoa, PessoaRequestDTO dto, boolean exigirDocumento) {
        String cpf = CpfUtils.normalizar(dto.cpf());
        String oab = dto.oabNumero() == null || dto.oabNumero().isBlank() ? null : dto.oabNumero().trim().toUpperCase();
        String oabUf = uf(dto.oabUf());

        if (cpf != null && !CpfUtils.isValido(cpf)) {
            throw new NegocioException("CPF_INVALIDO", "CPF inválido.");
        }
        TipoPessoa tipo = tipos.paraCadastro(pessoa.getEmpresa().getId(), dto.tipo(), pessoa.getTipo());
        if (exigirDocumento && cpf == null && (!tipo.exigeOab() || oab == null)) {
            throw new NegocioException("DOCUMENTO_OBRIGATORIO", tipo.exigeOab()
                    ? "Informe o CPF ou a OAB."
                    : "Informe o CPF.");
        }
        if (cpf != null) {
            pessoaRepository.findByEmpresaIdAndCpf(pessoa.getEmpresa().getId(), cpf).filter(p -> !p.getId().equals(pessoa.getId())).ifPresent(p -> {
                throw new NegocioException("CPF_DUPLICADO", "Já existe uma pessoa cadastrada com este CPF.");
            });
        }
        if (oab != null) {
            pessoaRepository.findByEmpresaIdAndOabNumeroAndOabUf(pessoa.getEmpresa().getId(), oab, oabUf).filter(p -> !p.getId().equals(pessoa.getId()))
                    .ifPresent(p -> {
                        throw new NegocioException("OAB_DUPLICADA", "Já existe uma pessoa cadastrada com esta OAB.");
                    });
        }

        pessoa.setNomeCompleto(dto.nomeCompleto().trim().replaceAll("\\s+", " "));
        pessoa.setCpf(cpf);
        pessoa.setOabNumero(oab);
        pessoa.setOabUf(oabUf);
        pessoa.setEmail(dto.email() == null || dto.email().isBlank() ? null : dto.email().trim().toLowerCase());
        String tel = dto.telefone() == null ? null : dto.telefone().replaceAll("\\D", "");
        pessoa.setTelefone(tel == null || tel.isEmpty() ? null : tel);
        pessoa.setTipo(tipo);
        pessoa.setLicenciadoOab(Boolean.TRUE.equals(dto.licenciadoOab()));
        pessoa.setInstituicaoEnsino(tipo.isEstudante() && dto.instituicaoEnsino() != null
                && !dto.instituicaoEnsino().isBlank() ? dto.instituicaoEnsino().trim() : null);
    }

    private static String uf(String uf) {
        return uf == null || uf.isBlank() ? "DF" : uf.trim().toUpperCase();
    }
}

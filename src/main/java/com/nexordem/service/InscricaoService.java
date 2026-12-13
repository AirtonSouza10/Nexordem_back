package com.nexordem.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.ComissaoPublicaDTO;
import com.nexordem.dto.InscricaoPublicaDTO;
import com.nexordem.dto.InscricaoRecebidaDTO;
import com.nexordem.dto.PessoaResponseDTO;
import com.nexordem.dto.UnidadePublicaDTO;
import com.nexordem.dto.VinculoResponseDTO;
import com.nexordem.entidade.Comissao;
import com.nexordem.entidade.Empresa;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.VinculoComissao;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.OrigemVinculo;
import com.nexordem.enumerator.StatusContato;
import com.nexordem.enumerator.StatusVinculo;
import com.nexordem.entidade.TipoPessoa;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mapper.PessoaMapper;
import com.nexordem.repository.ComissaoRepository;
import com.nexordem.repository.PessoaRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.repository.VinculoComissaoRepository;
import com.nexordem.security.EscopoUnidadeService;
import com.nexordem.utils.CpfUtils;
import com.nexordem.utils.TextoUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InscricaoService {

    private final UnidadeRepository unidadeRepository;
    private final ComissaoRepository comissaoRepository;
    private final PessoaRepository pessoaRepository;
    private final VinculoComissaoRepository vinculoRepository;
    private final EscopoUnidadeService escopo;
    private final PessoaMapper mapper;
    private final AuditoriaService auditoria;
    private final TipoPessoaService tipos;

    // ---------------------------- publico ----------------------------

    @Transactional(readOnly = true)
    public List<UnidadePublicaDTO> unidadesAtivas(Long empresaId) {
        return unidadeRepository.findByEmpresaIdAndAtivoTrueOrderByTipoAscNomeAsc(empresaId).stream()
                .map(u -> new UnidadePublicaDTO(u.getId(), u.getNome(), u.getTipo())).toList();
    }

    @Transactional(readOnly = true)
    public List<ComissaoPublicaDTO> comissoesAtivas(Long unidadeId) {
        unidadeRepository.findById(unidadeId).filter(Unidade::isAtivo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade", unidadeId));
        return comissaoRepository.findByUnidadeIdAndAtivoTrueOrderByNomeAsc(unidadeId).stream()
                .map(c -> new ComissaoPublicaDTO(c.getId(), c.getNome(), c.getDescricao())).toList();
    }

    /**
     * Cria ou localiza a pessoa (por CPF, ou pela OAB) e abre um vinculo PENDENTE em cada comissao escolhida.
     * Um cadastro existente so recebe dados que estavam faltando: o formulario publico nunca sobrescreve dados.
     */
    @Transactional
    public InscricaoRecebidaDTO inscrever(InscricaoPublicaDTO dto) {
        if (dto.site() != null && !dto.site().isBlank()) {
            return InscricaoRecebidaDTO.PADRAO; // robo: responde igual, sem gravar nada
        }
        if (!Boolean.TRUE.equals(dto.consentimento())) {
            throw new NegocioException("CONSENTIMENTO_OBRIGATORIO",
                    "É preciso concordar com o uso dos dados para a inscrição.");
        }
        String cpf = CpfUtils.normalizar(dto.cpf());
        if (cpf == null || !CpfUtils.isValido(cpf)) {
            throw new NegocioException("CPF_INVALIDO", "CPF inválido.");
        }
        String oab = dto.oabNumero() == null ? null : dto.oabNumero().replaceAll("[^0-9A-Za-z]", "").toUpperCase();
        oab = oab == null || oab.isEmpty() ? null : oab;
        String oabUf = dto.oabUf() == null || dto.oabUf().isBlank() ? "DF" : dto.oabUf().trim().toUpperCase();
        Unidade unidade = unidadeRepository.findById(dto.unidadeId()).filter(Unidade::isAtivo)
                .orElseThrow(() -> new NegocioException("UNIDADE_INVALIDA", "Selecione uma unidade válida."));
        com.nexordem.hub.EmpresaDaAcaoPublica.marcar(unidade.getEmpresa().getId());
        TipoPessoa tipoInformado = tipos.paraFormulario(unidade.getEmpresa().getId(), dto.tipo());
        if (tipoInformado.exigeOab() && oab == null) {
            throw new NegocioException("OAB_OBRIGATORIA", "Informe o número da OAB.");
        }
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(dto.comissaoIds()));
        List<Comissao> comissoes = comissaoRepository.findAllById(ids);
        if (comissoes.size() != ids.size() || comissoes.stream()
                .anyMatch(c -> !c.isAtivo() || !c.getUnidade().getId().equals(unidade.getId()))) {
            throw new NegocioException("COMISSAO_INVALIDA", "Selecione comissões ativas da unidade escolhida.");
        }

        Pessoa pessoa = localizarOuCriar(unidade.getEmpresa(), dto, tipoInformado, cpf, oab, oabUf);
        Cargo cargo = pessoa.getTipo().getCargoPadrao();
        RegrasCargo.validar(pessoa, cargo);

        for (Comissao comissao : comissoes) {
            Optional<VinculoComissao> existente = vinculoRepository.findByPessoaIdAndComissaoId(pessoa.getId(),
                    comissao.getId());
            if (existente.isPresent() && (existente.get().getStatus() == StatusVinculo.PENDENTE
                    || existente.get().getStatus() == StatusVinculo.APROVADO)) {
                continue; // ja inscrito ou ja participa: nada a fazer
            }
            VinculoComissao vinculo = existente.orElseGet(VinculoComissao::new);
            VinculoResponseDTO antes = vinculo.getId() == null ? null : mapper.toVinculo(vinculo);
            vinculo.setPessoa(pessoa);
            vinculo.setComissao(comissao);
            vinculo.setCargo(cargo);
            vinculo.setStatus(StatusVinculo.PENDENTE);
            vinculo.setStatusContato(StatusContato.SEM_MARCACAO);
            vinculo.setOrigem(OrigemVinculo.FORMULARIO);
            vinculo.setDataInscricao(LocalDateTime.now());
            vinculo.setDataAprovacao(null);
            vinculo.setAprovadoPor(null);
            vinculoRepository.saveAndFlush(vinculo);
            auditoria.registrar("VinculoComissao", vinculo.getId(),
                    antes == null ? AcaoAuditoria.CRIACAO : AcaoAuditoria.EDICAO, antes, mapper.toVinculo(vinculo));
        }
        return InscricaoRecebidaDTO.PADRAO;
    }

    private Pessoa localizarOuCriar(Empresa empresa, InscricaoPublicaDTO dto, TipoPessoa tipo, String cpf, String oab,
            String oabUf) {
        Optional<Pessoa> porCpf = pessoaRepository.findByEmpresaIdAndCpf(empresa.getId(), cpf);
        Optional<Pessoa> porOab = oab == null ? Optional.empty()
                : pessoaRepository.findByEmpresaIdAndOabNumeroAndOabUf(empresa.getId(), oab, oabUf);
        boolean conflito = porCpf.isPresent() && porOab.isPresent() && !porCpf.get().getId().equals(porOab.get().getId())
                || porCpf.isEmpty() && porOab.isPresent() && porOab.get().getCpf() != null;
        if (conflito) {
            throw new NegocioException("DADOS_NAO_CONFEREM",
                    "Os dados informados não conferem com um cadastro existente. Procure a sua unidade da OAB.");
        }
        String email = dto.email().trim().toLowerCase();
        String telefone = dto.telefone().replaceAll("\\D", "");
        String instituicao = dto.instituicaoEnsino() == null || dto.instituicaoEnsino().isBlank() ? null
                : dto.instituicaoEnsino().trim();

        Pessoa pessoa = porCpf.or(() -> porOab).orElse(null);
        if (pessoa == null) {
            pessoa = new Pessoa();
            pessoa.setEmpresa(empresa);
            pessoa.setNomeCompleto(dto.nomeCompleto().trim().replaceAll("\\s+", " "));
            pessoa.setCpf(cpf);
            pessoa.setOabNumero(tipo.exigeOab() || Boolean.TRUE.equals(dto.licenciadoOab()) ? oab : null);
            pessoa.setOabUf(oabUf);
            pessoa.setEmail(email);
            pessoa.setTelefone(telefone.isEmpty() ? null : telefone);
            pessoa.setTipo(tipo);
            pessoa.setLicenciadoOab(Boolean.TRUE.equals(dto.licenciadoOab()));
            pessoa.setInstituicaoEnsino(tipo.isEstudante() ? instituicao : null);
            pessoaRepository.saveAndFlush(pessoa);
            auditoria.registrar("Pessoa", pessoa.getId(), AcaoAuditoria.CRIACAO, null, mapper.toResponse(pessoa));
            return pessoa;
        }

        // cadastro existente: completa apenas o que esta faltando
        PessoaResponseDTO antes = mapper.toResponse(pessoa);
        boolean mudou = false;
        if (pessoa.getCpf() == null) {
            pessoa.setCpf(cpf);
            mudou = true;
        }
        if (pessoa.getOabNumero() == null && oab != null && porOab.isEmpty() && pessoa.getTipo().exigeOab()) {
            pessoa.setOabNumero(oab);
            pessoa.setOabUf(oabUf);
            mudou = true;
        }
        if (pessoa.getEmail() == null) {
            pessoa.setEmail(email);
            mudou = true;
        }
        if (pessoa.getTelefone() == null && !telefone.isEmpty()) {
            pessoa.setTelefone(telefone);
            mudou = true;
        }
        if (pessoa.getInstituicaoEnsino() == null && instituicao != null && pessoa.getTipo().isEstudante()) {
            pessoa.setInstituicaoEnsino(instituicao);
            mudou = true;
        }
        if (!pessoa.isAtivo()) {
            pessoa.setAtivo(true);
            mudou = true;
        }
        if (mudou) {
            pessoaRepository.saveAndFlush(pessoa);
            auditoria.registrar("Pessoa", pessoa.getId(), AcaoAuditoria.EDICAO, antes, mapper.toResponse(pessoa));
        }
        return pessoa;
    }

    // ---------------------------- gestao ----------------------------

    /** Fila de inscricoes (por padrao, as PENDENTES) das unidades do escopo do usuario. */
    @Transactional(readOnly = true)
    public Page<VinculoResponseDTO> listar(StatusVinculo status, Long unidadeId, Long comissaoId, String tipo,
            LocalDate de, LocalDate ate, String termo, Pageable pageable) {
        if (unidadeId != null) {
            escopo.verificarAcesso(unidadeId);
        }
        StatusVinculo filtroStatus = status == null ? StatusVinculo.PENDENTE : status;
        Specification<VinculoComissao> spec = (root, query, cb) -> cb.equal(root.get("status"), filtroStatus);
        var permitidas = escopo.unidadesPermitidas();
        if (permitidas.isPresent()) {
            spec = spec.and((root, query, cb) -> root.get("comissao").get("unidade").get("id").in(permitidas.get()));
        }
        if (unidadeId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("comissao").get("unidade").get("id"), unidadeId));
        }
        if (comissaoId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("comissao").get("id"), comissaoId));
        }
        if (tipo != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("pessoa").get("tipo").get("codigo"), tipo));
        }
        if (de != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("dataInscricao"), de.atStartOfDay()));
        }
        if (ate != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("dataInscricao"), ate.plusDays(1).atStartOfDay()));
        }
        if (termo != null && !termo.isBlank()) {
            String t = "%" + termo.trim().toLowerCase() + "%";
            String digitos = TextoUtils.digitosDeDocumento(termo);
            spec = spec.and((root, query, cb) -> {
                var pessoa = root.get("pessoa");
                var porNome = cb.like(cb.lower(pessoa.get("nomeCompleto")), t);
                if (digitos.isEmpty()) {
                    return porNome;
                }
                return cb.or(porNome, cb.like(pessoa.get("cpf"), "%" + digitos + "%"),
                        cb.like(pessoa.get("oabNumero"), "%" + digitos + "%"));
            });
        }
        return vinculoRepository.findAll(spec, pageable).map(mapper::toVinculo);
    }
}

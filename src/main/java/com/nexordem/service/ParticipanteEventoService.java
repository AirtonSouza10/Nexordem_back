package com.nexordem.service;

import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.dto.DadosParticipanteDTO;
import com.nexordem.dto.PessoaResponseDTO;
import com.nexordem.entidade.CategoriaParticipante;
import com.nexordem.entidade.Empresa;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.TipoPessoa;
import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.mapper.PessoaMapper;
import com.nexordem.repository.PessoaRepository;
import com.nexordem.repository.TipoPessoaRepository;
import com.nexordem.utils.CpfUtils;

import lombok.RequiredArgsConstructor;

/**
 * Localiza (por CPF ou OAB) ou cria a Pessoa de quem se inscreve num evento, sem duplicar cadastros.
 * Um cadastro existente so recebe dados que estavam faltando: a inscricao nunca sobrescreve dados (assim
 * quem conhece o CPF de alguem nao consegue trocar o e-mail dessa pessoa).
 */
@Service
@RequiredArgsConstructor
public class ParticipanteEventoService {

    /** Categorias que exigem o numero da OAB. */
    private static final Set<String> CATEGORIAS_ADVOCACIA = Set.of("ADVOGADO", "ADVOGADO_JOVEM");
    private static final Set<String> CATEGORIAS_ESTUDANTE = Set.of("ESTUDANTE", "ESTAGIARIO");

    private final PessoaRepository pessoaRepository;
    private final TipoPessoaRepository tipoRepository;
    private final PessoaMapper mapper;
    private final AuditoriaService auditoria;

    @Transactional
    public Pessoa localizarOuCriar(Empresa empresa, DadosParticipanteDTO dto, CategoriaParticipante categoria) {
        String cpf = CpfUtils.normalizar(dto.cpf());
        if (cpf == null || !CpfUtils.isValido(cpf)) {
            throw new NegocioException("CPF_INVALIDO", "CPF inválido.");
        }
        String oab = dto.oabNumero() == null ? null : dto.oabNumero().replaceAll("[^0-9A-Za-z]", "").toUpperCase();
        oab = oab == null || oab.isEmpty() ? null : oab;
        String oabUf = dto.oabUf() == null || dto.oabUf().isBlank() ? "DF" : dto.oabUf().trim().toUpperCase();
        if (CATEGORIAS_ADVOCACIA.contains(categoria.getCodigo()) && oab == null) {
            throw new NegocioException("OAB_OBRIGATORIA", "Informe o número da OAB.");
        }
        if (oab != null && !oab.matches("^[0-9]{1,8}[A-Z]?$")) {
            throw new NegocioException("OAB_INVALIDA", "Número da OAB inválido: use só os números (ex.: 12345).");
        }

        Optional<Pessoa> porCpf = pessoaRepository.findByEmpresaIdAndCpf(empresa.getId(), cpf);
        Optional<Pessoa> porOab = oab == null ? Optional.empty()
                : pessoaRepository.findByEmpresaIdAndOabNumeroAndOabUf(empresa.getId(), oab, oabUf);
        boolean conflito = porCpf.isPresent() && porOab.isPresent() && !porCpf.get().getId().equals(porOab.get().getId())
                || porCpf.isEmpty() && porOab.isPresent() && porOab.get().getCpf() != null;
        if (conflito) {
            throw new NegocioException("DADOS_NAO_CONFEREM",
                    "O CPF e a OAB informados não conferem com um cadastro existente. Procure a organização do evento.");
        }
        String email = dto.email().trim().toLowerCase();
        String telefone = dto.telefone() == null ? "" : dto.telefone().replaceAll("\\D", "");

        Pessoa pessoa = porCpf.or(() -> porOab).orElse(null);
        if (pessoa == null) {
            pessoa = new Pessoa();
            pessoa.setEmpresa(empresa);
            pessoa.setNomeCompleto(dto.nomeCompleto().trim().replaceAll("\\s+", " "));
            pessoa.setCpf(cpf);
            pessoa.setOabNumero(oab);
            pessoa.setOabUf(oabUf);
            pessoa.setEmail(email);
            pessoa.setTelefone(telefone.isEmpty() ? null : telefone);
            pessoa.setTipo(tipoPara(empresa.getId(), categoria, oab));
            pessoaRepository.saveAndFlush(pessoa);
            auditoria.registrar("Pessoa", pessoa.getId(), AcaoAuditoria.CRIACAO, null, mapper.toResponse(pessoa));
            return pessoa;
        }

        PessoaResponseDTO antes = mapper.toResponse(pessoa);
        boolean mudou = false;
        if (pessoa.getCpf() == null) {
            pessoa.setCpf(cpf);
            mudou = true;
        }
        if (pessoa.getOabNumero() == null && oab != null && porOab.isEmpty()) {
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
        if (mudou) {
            pessoaRepository.saveAndFlush(pessoa);
            auditoria.registrar("Pessoa", pessoa.getId(), AcaoAuditoria.EDICAO, antes, mapper.toResponse(pessoa));
        }
        return pessoa;
    }

    /** Tipo de pessoa de um cadastro novo: com OAB e advogado; estudante/estagiario; senao, ouvinte. */
    private TipoPessoa tipoPara(Long empresaId, CategoriaParticipante categoria, String oab) {
        String codigo = oab != null ? TipoPessoa.ADVOGADO
                : CATEGORIAS_ESTUDANTE.contains(categoria.getCodigo()) ? TipoPessoa.ESTUDANTE
                : TipoPessoa.MEMBRO_OUVINTE;
        return tipoRepository.findByEmpresaIdAndCodigo(empresaId, codigo)
                .orElseThrow(() -> new IllegalStateException("Tipo de pessoa padrão ausente: " + codigo));
    }
}

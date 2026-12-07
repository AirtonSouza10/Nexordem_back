package com.nexordem.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.nexordem.dto.PessoaResponseDTO;
import com.nexordem.dto.PessoaResumoDTO;
import com.nexordem.dto.PessoaVinculoDTO;
import com.nexordem.dto.VinculoResponseDTO;
import com.nexordem.entidade.Pessoa;
import com.nexordem.entidade.VinculoComissao;
import com.nexordem.utils.CpfUtils;

@Mapper(imports = CpfUtils.class)
public interface PessoaMapper {

    @Mapping(target = "cpfMascarado", expression = "java(CpfUtils.mascarar(pessoa.getCpf()))")
    @Mapping(target = "tipo", source = "tipo.codigo")
    @Mapping(target = "tipoNome", source = "tipo.nome")
    PessoaResumoDTO toResumo(Pessoa pessoa);

    @Mapping(target = "cpf", expression = "java(CpfUtils.formatar(pessoa.getCpf()))")
    @Mapping(target = "tipo", source = "tipo.codigo")
    @Mapping(target = "tipoNome", source = "tipo.nome")
    PessoaResponseDTO toResponse(Pessoa pessoa);

    @Mapping(target = "vinculoId", source = "id")
    @Mapping(target = "comissaoId", source = "comissao.id")
    @Mapping(target = "comissaoNome", source = "comissao.nome")
    @Mapping(target = "unidadeId", source = "comissao.unidade.id")
    @Mapping(target = "unidadeNome", source = "comissao.unidade.nome")
    PessoaVinculoDTO toPessoaVinculo(VinculoComissao vinculo);

    @Mapping(target = "comissaoId", source = "comissao.id")
    @Mapping(target = "comissaoNome", source = "comissao.nome")
    @Mapping(target = "pessoaId", source = "pessoa.id")
    @Mapping(target = "pessoaNome", source = "pessoa.nomeCompleto")
    @Mapping(target = "pessoaTipo", source = "pessoa.tipo.codigo")
    @Mapping(target = "pessoaTipoNome", source = "pessoa.tipo.nome")
    @Mapping(target = "cpfMascarado", expression = "java(CpfUtils.mascarar(vinculo.getPessoa().getCpf()))")
    @Mapping(target = "oabNumero", source = "pessoa.oabNumero")
    @Mapping(target = "oabUf", source = "pessoa.oabUf")
    @Mapping(target = "email", source = "pessoa.email")
    @Mapping(target = "telefone", source = "pessoa.telefone")
    @Mapping(target = "licenciadoOab", source = "pessoa.licenciadoOab")
    @Mapping(target = "aprovadoPorNome", source = "aprovadoPor.nome")
    @Mapping(target = "unidadeId", source = "comissao.unidade.id")
    @Mapping(target = "unidadeNome", source = "comissao.unidade.nome")
    VinculoResponseDTO toVinculo(VinculoComissao vinculo);
}

package com.nexordem.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.nexordem.dto.UnidadeResponseDTO;
import com.nexordem.dto.UnidadeResumoDTO;
import com.nexordem.entidade.Unidade;

@Mapper
public interface UnidadeMapper {

    @Mapping(target = "unidadePaiId", source = "unidadePai.id")
    @Mapping(target = "unidadePaiNome", source = "unidadePai.nome")
    UnidadeResponseDTO toResponse(Unidade unidade);

    UnidadeResumoDTO toResumo(Unidade unidade);
}

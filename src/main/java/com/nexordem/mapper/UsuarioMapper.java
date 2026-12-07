package com.nexordem.mapper;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import org.mapstruct.Mapper;

import com.nexordem.dto.UnidadeResumoDTO;
import com.nexordem.dto.UsuarioResponseDTO;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;

@Mapper(uses = UnidadeMapper.class)
public interface UsuarioMapper {

    UsuarioResponseDTO toResponse(Usuario usuario);

    default List<UnidadeResumoDTO> unidades(Set<Unidade> unidades) {
        return unidades.stream()
                .map(u -> new UnidadeResumoDTO(u.getId(), u.getNome(), u.getTipo()))
                .sorted(Comparator.comparing(UnidadeResumoDTO::nome))
                .toList();
    }
}

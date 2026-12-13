package com.nexordem.mapper;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.mapstruct.Mapper;

import com.nexordem.dto.UnidadeResumoDTO;
import com.nexordem.dto.UsuarioResponseDTO;
import com.nexordem.entidade.Sistema;
import com.nexordem.entidade.Unidade;
import com.nexordem.entidade.Usuario;
import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.enumerator.Perfil;

@Mapper(uses = UnidadeMapper.class)
public interface UsuarioMapper {

    /** Sem os nomes dos sistemas: os acessos saem so com o codigo do sistema conhecido no catalogo. */
    default UsuarioResponseDTO toResponse(Usuario usuario) {
        return toResponse(usuario, Map.of());
    }

    /** Com o catalogo de sistemas (id -> sistema) para nomear os acessos. */
    default UsuarioResponseDTO toResponse(Usuario usuario, Map<Long, Sistema> sistemas) {
        List<UsuarioResponseDTO.Acesso> acessos = usuario.getAcessos().entrySet().stream()
                .filter(e -> sistemas.containsKey(e.getKey()))
                .map(e -> new UsuarioResponseDTO.Acesso(sistemas.get(e.getKey()).getCodigo(),
                        sistemas.get(e.getKey()).getNome(), Perfil.valueOf(e.getValue().getPerfil()),
                        e.getValue().isAtivo()))
                .sorted(Comparator.comparing(UsuarioResponseDTO.Acesso::nome))
                .toList();
        return new UsuarioResponseDTO(usuario.getId(), usuario.getNome(), usuario.getEmail(),
                usuario.getPerfilGravado(), usuario.isAtivo(), unidades(usuario.getUnidades()),
                usuario.getCriadoEm(), usuario.getAtualizadoEm(), usuario.getPapel() == PapelPlataforma.ADMIN_EMPRESA,
                acessos);
    }

    default List<UnidadeResumoDTO> unidades(Set<Unidade> unidades) {
        return unidades.stream()
                .map(u -> new UnidadeResumoDTO(u.getId(), u.getNome(), u.getTipo()))
                .sorted(Comparator.comparing(UnidadeResumoDTO::nome))
                .toList();
    }
}

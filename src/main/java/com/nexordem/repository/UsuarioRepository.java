package com.nexordem.repository;

import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long>, JpaSpecificationExecutor<Usuario> {

    Optional<Usuario> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    @Query("select un.id from Usuario u join u.unidades un where u.id = :usuarioId")
    Set<Long> findIdsUnidades(@Param("usuarioId") Long usuarioId);

    long countByEmpresaId(Long empresaId);

    java.util.List<Usuario> findByEmpresaIdAndPapelOrderByNomeAsc(Long empresaId,
            com.nexordem.enumerator.PapelPlataforma papel);
}

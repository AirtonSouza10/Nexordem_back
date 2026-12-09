package com.nexordem.mailing.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.CategoriaContato;

public interface CategoriaContatoRepository extends JpaRepository<CategoriaContato, Long> {

    List<CategoriaContato> findByUnidadeIdOrderByNomeAsc(Long unidadeId);

    Optional<CategoriaContato> findByUnidadeIdAndNomeNormalizado(Long unidadeId, String nomeNormalizado);

    boolean existsByUnidadeIdAndNomeNormalizadoAndIdNot(Long unidadeId, String nomeNormalizado, Long id);

    boolean existsByUnidadeIdAndNomeNormalizado(Long unidadeId, String nomeNormalizado);

    /** [categoriaId, status, quantidade] dos contatos da unidade. */
    @Query("""
            select c.categoria.id, c.status, count(c) from Contato c
            where c.unidadeId = :unidadeId group by c.categoria.id, c.status""")
    List<Object[]> contarPorCategoriaEStatus(@Param("unidadeId") Long unidadeId);
}

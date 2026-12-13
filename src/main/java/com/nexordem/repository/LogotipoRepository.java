package com.nexordem.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.Logotipo;
import com.nexordem.enumerator.VarianteLogotipo;

public interface LogotipoRepository extends JpaRepository<Logotipo, Long> {

    @Query("""
            select l from Logotipo l join fetch l.arquivo left join fetch l.pngArquivo
            where l.ativo = true and l.empresaId = :empresaId and ((:unidadeId is null and l.unidade is null) or l.unidade.id = :unidadeId)
            order by l.variante, l.padrao desc, l.criadoEm desc
            """)
    List<Logotipo> listarAtivos(@Param("empresaId") Long empresaId, @Param("unidadeId") Long unidadeId);

    @Query("""
            select l from Logotipo l join fetch l.arquivo left join fetch l.pngArquivo
            where l.ativo = true and l.padrao = true and l.variante = :variante
              and l.empresaId = :empresaId and ((:unidadeId is null and l.unidade is null) or l.unidade.id = :unidadeId)
            """)
    Optional<Logotipo> buscarPadrao(@Param("empresaId") Long empresaId, @Param("unidadeId") Long unidadeId, @Param("variante") VarianteLogotipo variante);

    /** Tira o padrao dos demais logotipos da mesma (unidade, variante). */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("""
            update Logotipo l set l.padrao = false
            where l.padrao = true and l.variante = :variante and l.id <> :exceto
              and l.empresaId = :empresaId and ((:unidadeId is null and l.unidade is null) or l.unidade.id = :unidadeId)
            """)
    int limparPadrao(@Param("empresaId") Long empresaId, @Param("unidadeId") Long unidadeId, @Param("variante") VarianteLogotipo variante,
            @Param("exceto") Long exceto);
}

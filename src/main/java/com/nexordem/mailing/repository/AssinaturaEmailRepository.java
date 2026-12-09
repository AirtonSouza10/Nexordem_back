package com.nexordem.mailing.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.AssinaturaEmail;

public interface AssinaturaEmailRepository extends JpaRepository<AssinaturaEmail, Long> {

    /** Assinaturas que o usuario ve na unidade: as da unidade e as pessoais dele. */
    @Query("""
            select a from AssinaturaEmail a
            where a.unidadeId = :unidadeId and (a.usuarioId is null or a.usuarioId = :usuarioId)
            order by case when a.usuarioId is null then 1 else 0 end, a.padrao desc, lower(a.nome)
            """)
    List<AssinaturaEmail> visiveis(@Param("unidadeId") Long unidadeId, @Param("usuarioId") Long usuarioId);

    /** Tira a marca de padrao das outras do mesmo grupo (pessoais do usuario ou da unidade). */
    @Modifying(flushAutomatically = true)
    @Query("""
            update AssinaturaEmail a set a.padrao = false
            where a.unidadeId = :unidadeId and a.padrao = true and a.id <> :exceto
              and ((:usuarioId is null and a.usuarioId is null) or a.usuarioId = :usuarioId)
            """)
    int limparPadrao(@Param("unidadeId") Long unidadeId, @Param("usuarioId") Long usuarioId,
            @Param("exceto") Long exceto);
}

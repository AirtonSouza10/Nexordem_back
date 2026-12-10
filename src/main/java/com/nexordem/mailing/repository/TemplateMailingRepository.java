package com.nexordem.mailing.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.TemplateMailing;

public interface TemplateMailingRepository extends JpaRepository<TemplateMailing, Long> {

    /** Globais (de fabrica primeiro) e os da unidade. */
    @Query("""
            select t from TemplateMailing t
            where (t.unidadeId is null or t.unidadeId = :unidadeId) and t.ativo = :ativo
            order by t.sistema desc, case when t.unidadeId is null then 0 else 1 end, t.atualizadoEm desc
            """)
    List<TemplateMailing> visiveis(@Param("unidadeId") Long unidadeId, @Param("ativo") boolean ativo);

    Optional<TemplateMailing> findByChave(String chave);
}

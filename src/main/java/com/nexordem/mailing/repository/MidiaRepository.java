package com.nexordem.mailing.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.Midia;

public interface MidiaRepository extends JpaRepository<Midia, Long> {

    @Query("""
            select m from Midia m
            where m.unidadeId = :unidadeId and m.excluidoEm is null
              and (:termo is null or lower(m.nomeArquivo) like :termo)
            """)
    Page<Midia> listar(@Param("unidadeId") Long unidadeId, @Param("termo") String termo, Pageable pageable);

    Optional<Midia> findByIdAndExcluidoEmIsNull(Long id);

    /** Midias que apontam para o arquivo (inclusive tiradas da biblioteca: o arquivo continua valendo). */
    java.util.List<Midia> findByArquivoId(java.util.UUID arquivoId);
}

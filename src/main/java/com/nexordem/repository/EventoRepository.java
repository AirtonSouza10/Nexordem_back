package com.nexordem.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.nexordem.entidade.Evento;

public interface EventoRepository extends JpaRepository<Evento, Long>, JpaSpecificationExecutor<Evento> {

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    Optional<Evento> findBySlug(String slug);

    /** Trava a linha do evento ate o fim da transacao: serializa inscricoes (capacidade) e confirmacoes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Evento e where e.id = :id")
    Optional<Evento> travar(@Param("id") Long id);

    /** Eventos nas situacoes dadas que comecam entre as datas (lembretes). */
    @Query("""
            select e from Evento e join fetch e.unidade
            where e.status in :status and e.dataInicio > :de and e.dataInicio <= :ate""")
    java.util.List<Evento> comecandoEntre(@Param("status") java.util.Collection<com.nexordem.enumerator.StatusEvento> status,
            @Param("de") java.time.LocalDateTime de, @Param("ate") java.time.LocalDateTime ate);
}

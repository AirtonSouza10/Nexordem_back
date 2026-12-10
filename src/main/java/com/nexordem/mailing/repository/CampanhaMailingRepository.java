package com.nexordem.mailing.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.CampanhaMailing;
import com.nexordem.mailing.enumerator.StatusCampanha;

import jakarta.persistence.LockModeType;

public interface CampanhaMailingRepository extends JpaRepository<CampanhaMailing, Long> {

    @Query("""
            select c from CampanhaMailing c where c.unidadeId = :unidadeId
            and (:status is null or c.status = :status)
            and (:termo = '' or lower(c.nome) like concat('%', :termo, '%') or lower(c.assunto) like concat('%', :termo, '%'))""")
    Page<CampanhaMailing> buscar(@Param("unidadeId") Long unidadeId, @Param("status") StatusCampanha status,
            @Param("termo") String termo, Pageable pageable);

    /** Trava a linha da campanha: o disparo, a pausa e o cancelamento nao correm ao mesmo tempo. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CampanhaMailing c where c.id = :id")
    Optional<CampanhaMailing> travar(@Param("id") Long id);

    @Query("""
            select c.id from CampanhaMailing c
            where c.status = com.nexordem.mailing.enumerator.StatusCampanha.AGENDADA and c.agendadaPara <= :agora
            order by c.agendadaPara""")
    List<Long> agendadasVencidas(@Param("agora") LocalDateTime agora);

    /**
     * Passa de AGENDADA para ENVIANDO numa so instrucao: com mais de um processo, so um consegue (devolve 1) e
     * so ele congela os destinatarios.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update CampanhaMailing c set c.status = com.nexordem.mailing.enumerator.StatusCampanha.ENVIANDO,
            c.iniciadaEm = :agora, c.atualizadoEm = :agora
            where c.id = :id and c.status = com.nexordem.mailing.enumerator.StatusCampanha.AGENDADA
            and c.agendadaPara <= :agora""")
    int reservar(@Param("id") Long id, @Param("agora") LocalDateTime agora);

    List<CampanhaMailing> findByStatusOrderByIniciadaEmAscIdAsc(StatusCampanha status);

    @Query("""
            select c.id from CampanhaMailing c where c.status in :status
            or (c.status = com.nexordem.mailing.enumerator.StatusCampanha.CANCELADA and c.concluidaEm > :desde)""")
    List<Long> emAndamento(@Param("status") Collection<StatusCampanha> status, @Param("desde") LocalDateTime desde);
}

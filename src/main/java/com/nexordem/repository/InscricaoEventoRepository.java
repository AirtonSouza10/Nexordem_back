package com.nexordem.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.InscricaoEvento;
import com.nexordem.enumerator.StatusInscricao;

public interface InscricaoEventoRepository
        extends JpaRepository<InscricaoEvento, Long>, JpaSpecificationExecutor<InscricaoEvento> {

    boolean existsByCodigo(String codigo);

    Optional<InscricaoEvento> findByCodigo(String codigo);

    Optional<InscricaoEvento> findByEventoIdAndPessoaId(Long eventoId, Long pessoaId);

    long countByEventoIdAndStatusIn(Long eventoId, Collection<StatusInscricao> status);

    /** Inscricoes ativas por lote (o limite de quantidade conta pendentes e confirmadas). */
    @Query("""
            select i.lote.id, count(i) from InscricaoEvento i where i.evento.id = :eventoId and i.lote is not null
            and i.status in :status group by i.lote.id""")
    List<Object[]> contarPorLote(@Param("eventoId") Long eventoId, @Param("status") Collection<StatusInscricao> status);

    @Query("select i.status, count(i) from InscricaoEvento i where i.evento.id = :eventoId group by i.status")
    List<Object[]> contarPorStatus(@Param("eventoId") Long eventoId);

    /** Primeiro da lista de espera (ordem de chegada). */
    Optional<InscricaoEvento> findFirstByEventoIdAndStatusOrderByDataInscricaoAscIdAsc(Long eventoId,
            StatusInscricao status);

    @Query("select i from InscricaoEvento i join fetch i.pessoa where i.evento.id = :eventoId and i.status in :status")
    List<InscricaoEvento> listarPorStatus(@Param("eventoId") Long eventoId,
            @Param("status") Collection<StatusInscricao> status);

    /** Por evento da lista: quantas inscricoes em cada um, nas situacoes pedidas. */
    @Query("""
            select i.evento.id, count(i) from InscricaoEvento i where i.evento.id in :ids and i.status in :status
            group by i.evento.id""")
    List<Object[]> contarPorEventos(@Param("ids") Collection<Long> ids,
            @Param("status") Collection<StatusInscricao> status);
}

package com.nexordem.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.EmailMensagem;
import com.nexordem.enumerator.StatusEmail;

public interface EmailMensagemRepository extends JpaRepository<EmailMensagem, Long> {

    boolean existsByChave(String chave);

    long countByEnviadoEmAfter(LocalDateTime desde);

    long countByUnidadeIdAndFinalidadeAndEnviadoEmAfter(Long unidadeId, com.nexordem.enumerator.FinalidadeEmail finalidade,
            LocalDateTime desde);

    /** Proximos da fila, travados para este processo (outro processo no mesmo banco pula as linhas travadas). */
    @Query(value = """
            select id from email_mensagem
            where status = 'PENDENTE' and proxima_tentativa_em <= :agora
            order by proxima_tentativa_em, id
            limit :quantidade
            for update skip locked""", nativeQuery = true)
    List<Long> proximosDaFila(@Param("agora") LocalDateTime agora, @Param("quantidade") int quantidade);

    /** Mensagens presas em ENVIANDO (processo caiu no meio do envio) voltam para a fila. */
    @Modifying
    @Query("""
            update EmailMensagem m set m.status = com.nexordem.enumerator.StatusEmail.PENDENTE
            where m.status = com.nexordem.enumerator.StatusEmail.ENVIANDO and m.atualizadoEm < :limite""")
    int liberarPresas(@Param("limite") LocalDateTime limite);

    @Query("""
            select m from EmailMensagem m where m.eventoId = :eventoId
            and (:status is null or m.status = :status)""")
    Page<EmailMensagem> doEvento(@Param("eventoId") Long eventoId, @Param("status") StatusEmail status,
            Pageable pageable);

    @Query("""
            select m.status, count(m) from EmailMensagem m where m.eventoId = :eventoId group by m.status""")
    List<Object[]> contarPorStatus(@Param("eventoId") Long eventoId);

    List<EmailMensagem> findByEventoIdAndStatus(Long eventoId, StatusEmail status);

    @Query("""
            select m from EmailMensagem m where m.envioId = :envioId
            and (:status is null or m.status = :status)""")
    Page<EmailMensagem> daCampanha(@Param("envioId") Long envioId, @Param("status") StatusEmail status,
            Pageable pageable);

    @Query("""
            select m.status, count(m) from EmailMensagem m where m.envioId = :envioId group by m.status""")
    List<Object[]> contarPorStatusDaCampanha(@Param("envioId") Long envioId);

    List<EmailMensagem> findByEnvioIdAndStatus(Long envioId, StatusEmail status);

    List<EmailMensagem> findByEnvioIdAndStatusIn(Long envioId, java.util.Collection<StatusEmail> status);
}

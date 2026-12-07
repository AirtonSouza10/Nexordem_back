package com.nexordem.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.EnvioEmail;
import com.nexordem.enumerator.StatusEnvioEmail;

public interface EnvioEmailRepository extends JpaRepository<EnvioEmail, Long> {

    List<EnvioEmail> findByEventoIdOrderByIdDesc(Long eventoId);

    List<EnvioEmail> findByStatusAndAgendadoParaLessThanEqual(StatusEnvioEmail status, LocalDateTime limite);

    List<EnvioEmail> findByStatus(StatusEnvioEmail status);

    /** Passa a agendada para ENVIANDO so se ainda estiver agendada (0: outro processo pegou ou foi cancelada). */
    @Modifying
    @Query("""
            update EnvioEmail e set e.status = com.nexordem.enumerator.StatusEnvioEmail.ENVIANDO
            where e.id = :id and e.status = com.nexordem.enumerator.StatusEnvioEmail.AGENDADO""")
    int reservar(@Param("id") Long id);
}

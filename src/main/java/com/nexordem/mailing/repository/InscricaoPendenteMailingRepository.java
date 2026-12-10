package com.nexordem.mailing.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.mailing.entidade.InscricaoPendenteMailing;

public interface InscricaoPendenteMailingRepository extends JpaRepository<InscricaoPendenteMailing, Long> {

    Optional<InscricaoPendenteMailing> findByToken(String token);

    boolean existsByUnidadeIdAndEmailAndCriadoEmAfter(Long unidadeId, String email, LocalDateTime desde);
}

package com.nexordem.mailing.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.mailing.entidade.RemetenteMailing;

public interface RemetenteMailingRepository extends JpaRepository<RemetenteMailing, Long> {

    List<RemetenteMailing> findByUnidadeIdOrderByNomeAsc(Long unidadeId);

    Optional<RemetenteMailing> findByUnidadeIdAndEmail(Long unidadeId, String email);

    Optional<RemetenteMailing> findByTokenVerificacao(String token);

    boolean existsByUnidadeIdAndEmailAndVerificadoTrue(Long unidadeId, String email);
}

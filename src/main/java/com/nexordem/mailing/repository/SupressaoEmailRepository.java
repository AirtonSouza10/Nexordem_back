package com.nexordem.mailing.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.SupressaoEmail;

public interface SupressaoEmailRepository extends JpaRepository<SupressaoEmail, Long> {

    Optional<SupressaoEmail> findByUnidadeIdAndEmail(Long unidadeId, String email);

    boolean existsByUnidadeIdAndEmail(Long unidadeId, String email);

    void deleteByUnidadeIdAndEmail(Long unidadeId, String email);

    @Query("select s.email from SupressaoEmail s where s.unidadeId = :unidadeId and s.email in :emails")
    List<String> suprimidos(@Param("unidadeId") Long unidadeId, @Param("emails") Collection<String> emails);

    @Query("""
            select s from SupressaoEmail s where s.unidadeId = :unidadeId
            and (:termo = '' or s.email like concat('%', :termo, '%'))""")
    Page<SupressaoEmail> buscar(@Param("unidadeId") Long unidadeId, @Param("termo") String termo, Pageable pageable);
}

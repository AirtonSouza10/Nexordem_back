package com.nexordem.mailing.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.TemplateMailingVersao;

public interface TemplateMailingVersaoRepository extends JpaRepository<TemplateMailingVersao, Long> {

    List<TemplateMailingVersao> findByTemplateIdOrderByVersaoDesc(Long templateId);

    Optional<TemplateMailingVersao> findByTemplateIdAndVersao(Long templateId, int versao);

    /** Mantem so as versoes mais recentes. */
    @Modifying
    @Query("delete from TemplateMailingVersao v where v.templateId = :templateId and v.versao < :minima")
    int apagarAntigas(@Param("templateId") Long templateId, @Param("minima") int minima);
}

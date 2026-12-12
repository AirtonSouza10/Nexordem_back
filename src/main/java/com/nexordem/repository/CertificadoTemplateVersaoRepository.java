package com.nexordem.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.CertificadoTemplateVersao;

public interface CertificadoTemplateVersaoRepository extends JpaRepository<CertificadoTemplateVersao, Long> {

    List<CertificadoTemplateVersao> findByTemplateIdOrderByVersaoDesc(Long templateId);

    Optional<CertificadoTemplateVersao> findByTemplateIdAndVersao(Long templateId, int versao);
}

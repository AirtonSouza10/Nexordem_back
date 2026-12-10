package com.nexordem.mailing.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.mailing.entidade.FormularioMailing;

public interface FormularioMailingRepository extends JpaRepository<FormularioMailing, Long> {
}

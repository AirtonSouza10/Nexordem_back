package com.nexordem.mailing.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.mailing.entidade.ConfiguracaoMailing;

public interface ConfiguracaoMailingRepository extends JpaRepository<ConfiguracaoMailing, Long> {
}

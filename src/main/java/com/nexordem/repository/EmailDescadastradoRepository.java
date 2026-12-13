package com.nexordem.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.EmailDescadastrado;

public interface EmailDescadastradoRepository extends JpaRepository<EmailDescadastrado, EmailDescadastrado.Chave> {
}

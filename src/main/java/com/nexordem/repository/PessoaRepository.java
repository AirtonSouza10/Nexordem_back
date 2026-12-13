package com.nexordem.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.nexordem.entidade.Pessoa;

public interface PessoaRepository extends JpaRepository<Pessoa, Long>, JpaSpecificationExecutor<Pessoa> {

    Optional<Pessoa> findByEmpresaIdAndCpf(Long empresaId, String cpf);

    Optional<Pessoa> findByEmpresaIdAndOabNumeroAndOabUf(Long empresaId, String oabNumero, String oabUf);

    Optional<Pessoa> findByIdAndEmpresaId(Long id, Long empresaId);
}

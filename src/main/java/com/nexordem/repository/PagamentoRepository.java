package com.nexordem.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.Pagamento;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    List<Pagamento> findByInscricaoIdOrderByCriadoEmDescIdDesc(Long inscricaoId);
}

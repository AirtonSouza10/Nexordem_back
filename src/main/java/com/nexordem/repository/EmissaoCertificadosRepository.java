package com.nexordem.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.nexordem.entidade.EmissaoCertificados;
import com.nexordem.enumerator.StatusEmissao;

public interface EmissaoCertificadosRepository extends JpaRepository<EmissaoCertificados, Long> {

    Optional<EmissaoCertificados> findFirstByEventoIdOrderByIdDesc(Long eventoId);

    boolean existsByEventoIdAndStatus(Long eventoId, StatusEmissao status);

    List<EmissaoCertificados> findByStatus(StatusEmissao status);

    /** Emissoes interrompidas (reinicio do servidor) ficam como falha. */
    @Modifying
    @Query("""
            update EmissaoCertificados e set e.status = com.nexordem.enumerator.StatusEmissao.FALHA,
            e.concluidaEm = CURRENT_TIMESTAMP where e.status = com.nexordem.enumerator.StatusEmissao.PROCESSANDO""")
    int encerrarInterrompidas();
}

package com.nexordem.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nexordem.entidade.FonteEnviada;

public interface FonteEnviadaRepository extends JpaRepository<FonteEnviada, Long> {

    List<FonteEnviada> findByUnidadeIdAndAtivoTrueOrderByFamiliaAscPesoAscEstiloAsc(Long unidadeId);

    List<FonteEnviada> findByUnidadeIdInAndAtivoTrue(Collection<Long> unidades);

    boolean existsByArquivoIdAndAtivoTrue(UUID arquivoId);
}

package com.nexordem.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.nexordem.entidade.CertificadoTemplate;

public interface CertificadoTemplateRepository extends JpaRepository<CertificadoTemplate, Long> {

    Optional<CertificadoTemplate> findByChave(String chave);

    /** Conversao de um modelo antigo (no maximo uma). */
    Optional<CertificadoTemplate> findByModeloLegadoId(Long modeloLegadoId);

    /** Templates do sistema e das unidades informadas (sem as personalizacoes de evento). */
    @Query("select t from CertificadoTemplate t left join t.unidade u where t.eventoId is null"
            + " and (u is null or u.id in :unidades) order by t.fabrica desc, t.nome")
    List<CertificadoTemplate> visiveis(Collection<Long> unidades);

    @Query("select t from CertificadoTemplate t where t.eventoId is null order by t.fabrica desc, t.nome")
    List<CertificadoTemplate> todosSemEvento();
}

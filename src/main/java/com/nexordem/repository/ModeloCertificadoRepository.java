package com.nexordem.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.ModeloCertificado;

public interface ModeloCertificadoRepository extends JpaRepository<ModeloCertificado, Long> {

    @Query("""
            select m from ModeloCertificado m left join fetch m.unidade
            where m.unidade is null or m.unidade.id in :unidades order by m.padrao desc, m.nome""")
    List<ModeloCertificado> listarVisiveis(@Param("unidades") Collection<Long> unidades);

    @Query("select m from ModeloCertificado m left join fetch m.unidade order by m.padrao desc, m.nome")
    List<ModeloCertificado> listarTodos();

    /** Modelos ativos que a unidade pode usar: os dela antes dos do sistema todo. */
    @Query("""
            select m from ModeloCertificado m where m.ativo = true and (m.unidade is null or m.unidade.id = :unidadeId)
            order by case when m.unidade is null then 1 else 0 end, m.padrao desc, m.id""")
    List<ModeloCertificado> ativosPara(@Param("unidadeId") Long unidadeId);

    List<ModeloCertificado> findByImagemFundoId(java.util.UUID arquivoId);
}

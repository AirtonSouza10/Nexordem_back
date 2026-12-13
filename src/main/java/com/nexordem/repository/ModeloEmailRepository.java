package com.nexordem.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.ModeloEmail;
import com.nexordem.enumerator.FinalidadeEmail;

public interface ModeloEmailRepository extends JpaRepository<ModeloEmail, Long> {

    @Query("""
            select m from ModeloEmail m left join fetch m.unidade
            where m.empresaId = :empresaId and (m.unidade is null or m.unidade.id in :unidades)
            order by m.finalidade, m.nome""")
    List<ModeloEmail> listarVisiveis(@Param("empresaId") Long empresaId,
            @Param("unidades") Collection<Long> unidades);

    /** Modelos ativos da finalidade para a unidade: os da unidade vem antes dos gerais da empresa dela. */
    @Query("""
            select m from ModeloEmail m
            where m.ativo = true and m.migradoEm is null and m.finalidade = :finalidade
            and m.empresaId = (select u.empresa.id from Unidade u where u.id = :unidadeId)
            and (m.unidade is null or m.unidade.id = :unidadeId)
            order by case when m.unidade is null then 1 else 0 end, m.atualizadoEm desc""")
    List<ModeloEmail> ativosPara(@Param("finalidade") FinalidadeEmail finalidade, @Param("unidadeId") Long unidadeId);

    /** Modelos antigos gerais (sem unidade) ativos da finalidade, de qualquer empresa. */
    @Query("""
            select m from ModeloEmail m
            where m.ativo = true and m.migradoEm is null and m.finalidade = :finalidade and m.unidade is null""")
    List<ModeloEmail> ativosGeraisPara(@Param("finalidade") FinalidadeEmail finalidade);

    /** Todos os modelos, na ordem em que os envios os escolhem (os da unidade e os mais recentes primeiro). */
    @Query("""
            select m from ModeloEmail m left join fetch m.unidade where m.empresaId = :empresaId
            order by case when m.unidade is null then 1 else 0 end, m.unidade.id, m.finalidade,
                     m.ativo desc, m.atualizadoEm desc""")
    List<ModeloEmail> paraMigrar(@Param("empresaId") Long empresaId);
}

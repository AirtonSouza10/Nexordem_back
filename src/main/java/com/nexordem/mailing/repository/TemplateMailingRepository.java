package com.nexordem.mailing.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.TemplateMailing;

public interface TemplateMailingRepository extends JpaRepository<TemplateMailing, Long> {

    /** Globais (de fabrica primeiro, depois os gerais da empresa da unidade) e os da unidade. */
    @Query("""
            select t from TemplateMailing t
            where (t.unidadeId = :unidadeId or (t.unidadeId is null and (t.empresaId is null or t.empresaId = (select u.empresa.id from Unidade u where u.id = :unidadeId)))) and t.ativo = :ativo
            order by t.sistema desc, case when t.unidadeId is null then 0 else 1 end, t.atualizadoEm desc
            """)
    List<TemplateMailing> visiveis(@Param("unidadeId") Long unidadeId, @Param("ativo") boolean ativo);

    Optional<TemplateMailing> findByChave(String chave);

    /** Galeria de um escopo: globais (de fabrica primeiro) e os da unidade, sem os personalizados de eventos. */
    @Query("""
            select t from TemplateMailing t
            where (t.unidadeId = :unidadeId or (t.unidadeId is null and (t.empresaId is null or t.empresaId = (select u.empresa.id from Unidade u where u.id = :unidadeId)))) and t.ativo = :ativo and t.eventoId is null
              and t.escopo in :escopos
            order by t.sistema desc, case when t.unidadeId is null then 0 else 1 end, t.atualizadoEm desc
            """)
    List<TemplateMailing> visiveis(@Param("unidadeId") Long unidadeId, @Param("ativo") boolean ativo,
            @Param("escopos") java.util.Collection<com.nexordem.mailing.enumerator.EscopoTemplate> escopos);

    /** Personalizado ativo de um evento para a finalidade. */
    Optional<TemplateMailing> findFirstByEventoIdAndFinalidadeAndAtivoTrue(Long eventoId,
            com.nexordem.enumerator.FinalidadeEmailEvento finalidade);

    /** Padrao ativo da finalidade numa unidade. */
    @Query("""
            select t from TemplateMailing t
            where t.unidadeId = :unidadeId and t.finalidade = :finalidade and t.padrao and t.ativo
              and t.eventoId is null
            """)
    Optional<TemplateMailing> padraoDaUnidade(@Param("unidadeId") Long unidadeId,
            @Param("finalidade") com.nexordem.enumerator.FinalidadeEmailEvento finalidade);

    /** Padrao ativo de fabrica (compartilhado por todas as empresas) da finalidade. */
    @Query("""
            select t from TemplateMailing t
            where t.unidadeId is null and t.empresaId is null and t.finalidade = :finalidade and t.padrao and t.ativo
              and t.eventoId is null
            """)
    Optional<TemplateMailing> padraoDeFabrica(
            @Param("finalidade") com.nexordem.enumerator.FinalidadeEmailEvento finalidade);

    /**
     * Padroes gerais (sem unidade) que valem para a unidade: o da empresa dela primeiro, depois o de fabrica. Sem
     * unidade, so o de fabrica.
     */
    @Query("""
            select t from TemplateMailing t
            where t.unidadeId is null and t.finalidade = :finalidade and t.padrao and t.ativo and t.eventoId is null
              and (t.empresaId is null or t.empresaId = (select u.empresa.id from Unidade u where u.id = :unidadeId))
            order by case when t.empresaId is null then 1 else 0 end
            """)
    List<TemplateMailing> padroesGerais(@Param("unidadeId") Long unidadeId,
            @Param("finalidade") com.nexordem.enumerator.FinalidadeEmailEvento finalidade);

    /** Padrao ativo geral (sem unidade) da propria empresa para a finalidade. */
    @Query("""
            select t from TemplateMailing t
            where t.unidadeId is null and t.empresaId = :empresaId and t.finalidade = :finalidade and t.padrao
              and t.ativo and t.eventoId is null
            """)
    Optional<TemplateMailing> padraoDaEmpresa(@Param("empresaId") Long empresaId,
            @Param("finalidade") com.nexordem.enumerator.FinalidadeEmailEvento finalidade);

    /** Modelos de uma finalidade para escolher no evento: os do sistema (de fabrica primeiro) e os da unidade. */
    @Query("""
            select t from TemplateMailing t
            where t.escopo = com.nexordem.mailing.enumerator.EscopoTemplate.EVENTO_TRANSACIONAL
              and t.finalidade = :finalidade and t.ativo and t.eventoId is null
              and (t.unidadeId = :unidadeId or (t.unidadeId is null and (t.empresaId is null or t.empresaId = (select u.empresa.id from Unidade u where u.id = :unidadeId))))
            order by t.padrao desc, t.sistema desc, t.nome
            """)
    List<TemplateMailing> modelosDaFinalidade(@Param("unidadeId") Long unidadeId,
            @Param("finalidade") com.nexordem.enumerator.FinalidadeEmailEvento finalidade);

    /** Padroes ativos da finalidade no nivel (unidade, ou geral da empresa), para trocar o padrao. */
    @Query("""
            select t from TemplateMailing t
            where ((:unidadeId is null and t.unidadeId is null and t.empresaId = :empresaId) or t.unidadeId = :unidadeId)
              and t.finalidade = :finalidade and t.padrao and t.ativo and t.eventoId is null
            """)
    List<TemplateMailing> padroesNoNivel(@Param("empresaId") Long empresaId, @Param("unidadeId") Long unidadeId,
            @Param("finalidade") com.nexordem.enumerator.FinalidadeEmailEvento finalidade);

    /** Templates criados na migracao a partir de um modelo antigo. */
    List<TemplateMailing> findByLegadoModeloId(Long legadoModeloId);

    /** Pontos de partida das campanhas do evento: divulgacao e comunicado, de fabrica e da unidade. */
    @Query("""
            select t from TemplateMailing t
            where t.ativo and t.eventoId is null and (t.unidadeId = :unidadeId or (t.unidadeId is null and (t.empresaId is null or t.empresaId = (select u.empresa.id from Unidade u where u.id = :unidadeId))))
              and (t.escopo = com.nexordem.mailing.enumerator.EscopoTemplate.EVENTO_DIVULGACAO
                   or (t.escopo = com.nexordem.mailing.enumerator.EscopoTemplate.EVENTO_TRANSACIONAL
                       and t.finalidade = com.nexordem.enumerator.FinalidadeEmailEvento.COMUNICADO_PARTICIPANTES))
            order by t.sistema desc, case when t.escopo = com.nexordem.mailing.enumerator.EscopoTemplate.EVENTO_DIVULGACAO then 0 else 1 end, t.nome
            """)
    List<TemplateMailing> modelosDeCampanha(@Param("unidadeId") Long unidadeId);
}

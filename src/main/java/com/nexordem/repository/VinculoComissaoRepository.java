package com.nexordem.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.VinculoComissao;
import com.nexordem.enumerator.Cargo;
import com.nexordem.enumerator.StatusVinculo;

public interface VinculoComissaoRepository
        extends JpaRepository<VinculoComissao, Long>, JpaSpecificationExecutor<VinculoComissao> {

    Optional<VinculoComissao> findByPessoaIdAndComissaoId(Long pessoaId, Long comissaoId);

    boolean existsByComissaoIdAndCargoAndStatusAndIdNot(Long comissaoId, Cargo cargo, StatusVinculo status, Long id);

    boolean existsByComissaoIdAndCargoAndStatus(Long comissaoId, Cargo cargo, StatusVinculo status);

    @Query("select count(distinct v.cargo) from VinculoComissao v where v.comissao.id = :comissaoId "
            + "and v.status = com.nexordem.enumerator.StatusVinculo.APROVADO and v.cargo in :cargos")
    long contarCargosPreenchidos(@Param("comissaoId") Long comissaoId, @Param("cargos") Collection<Cargo> cargos);

    /** Linhas: [comissaoId, cargo, status, quantidade]. */
    @Query("select v.comissao.id, v.cargo, v.status, count(v) from VinculoComissao v "
            + "where v.comissao.id in :ids group by v.comissao.id, v.cargo, v.status")
    List<Object[]> contarPorComissao(@Param("ids") Collection<Long> ids);

    @Query("select v from VinculoComissao v join fetch v.comissao c join fetch c.unidade "
            + "where v.pessoa.id = :pessoaId order by c.nome")
    List<VinculoComissao> findByPessoaComComissao(@Param("pessoaId") Long pessoaId);

    @Query("select distinct v.comissao.unidade.id from VinculoComissao v where v.pessoa.id = :pessoaId")
    Set<Long> findUnidadesDaPessoa(@Param("pessoaId") Long pessoaId);

    /** Pessoas distintas com vinculo APROVADO em comissoes ativas da unidade. Linhas: [codigo, nome, quantidade]. */
    @Query("select p.tipo.codigo, p.tipo.nome, count(distinct p.id) from VinculoComissao v join v.pessoa p "
            + "where v.comissao.unidade.id = :unidadeId and v.comissao.ativo = true "
            + "and v.status = com.nexordem.enumerator.StatusVinculo.APROVADO "
            + "group by p.tipo.codigo, p.tipo.nome, p.tipo.ordem order by p.tipo.ordem, p.tipo.nome")
    List<Object[]> contarPessoasPorTipo(@Param("unidadeId") Long unidadeId);

    /** Integrantes APROVADOS das comissoes ativas da unidade (para exportacao). */
    @Query("select v from VinculoComissao v join fetch v.comissao c join fetch c.unidade join fetch v.pessoa p "
            + "join fetch p.tipo left join fetch v.aprovadoPor where c.unidade.id = :unidadeId and c.ativo = true "
            + "and v.status = com.nexordem.enumerator.StatusVinculo.APROVADO order by c.nome, p.nomeCompleto")
    List<VinculoComissao> findAprovadosDaUnidade(@Param("unidadeId") Long unidadeId);

    boolean existsByPessoaIdAndStatusNotIn(Long pessoaId, Collection<StatusVinculo> status);

    /** Comissoes ativas da unidade em que a pessoa tem vinculo APROVADO (regra de desconto por comissao). */
    @Query("select v.comissao.id from VinculoComissao v where v.pessoa.id = :pessoaId "
            + "and v.comissao.unidade.id = :unidadeId and v.comissao.ativo = true "
            + "and v.status = com.nexordem.enumerator.StatusVinculo.APROVADO")
    Set<Long> findComissoesAprovadasNaUnidade(@Param("pessoaId") Long pessoaId, @Param("unidadeId") Long unidadeId);

    /** Pessoas com vinculo APROVADO na comissao (inscricao em lote num evento). */
    @Query("select distinct v.pessoa from VinculoComissao v where v.comissao.id = :comissaoId "
            + "and v.status = com.nexordem.enumerator.StatusVinculo.APROVADO")
    List<com.nexordem.entidade.Pessoa> findPessoasAprovadasDaComissao(@Param("comissaoId") Long comissaoId);
}

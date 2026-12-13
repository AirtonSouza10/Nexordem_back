package com.nexordem.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.InscricaoComissaoPosse;

public interface InscricaoComissaoPosseRepository extends JpaRepository<InscricaoComissaoPosse, Long> {

    @Query("select x from InscricaoComissaoPosse x join fetch x.comissao where x.inscricao.id = :inscricaoId "
            + "order by x.comissao.nome")
    List<InscricaoComissaoPosse> daInscricao(@Param("inscricaoId") Long inscricaoId);

    @Query("select x from InscricaoComissaoPosse x join fetch x.comissao where x.inscricao.id in :ids "
            + "order by x.comissao.nome")
    List<InscricaoComissaoPosse> dasInscricoes(@Param("ids") Collection<Long> ids);

    Optional<InscricaoComissaoPosse> findByInscricaoIdAndComissaoId(Long inscricaoId, Long comissaoId);

    boolean existsByInscricaoIdAndComissaoId(Long inscricaoId, Long comissaoId);
}

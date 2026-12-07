package com.nexordem.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.RegraDesconto;

public interface RegraDescontoRepository extends JpaRepository<RegraDesconto, Long> {

    @Query("""
            select distinct r from RegraDesconto r left join fetch r.categoria left join fetch r.comissao
            left join fetch r.cpfs where r.evento.id = :eventoId order by r.prioridade desc, r.id""")
    List<RegraDesconto> listarDoEvento(@Param("eventoId") Long eventoId);

    /** Modelos do sistema todo (unidade nula) e das unidades informadas. */
    @Query("""
            select distinct r from RegraDesconto r left join fetch r.categoria left join fetch r.comissao
            left join fetch r.unidade left join fetch r.cpfs
            where r.evento is null and (r.unidade is null or r.unidade.id in :unidades) order by r.nome""")
    List<RegraDesconto> listarModelos(@Param("unidades") Collection<Long> unidades);

    @Query("""
            select distinct r from RegraDesconto r left join fetch r.categoria left join fetch r.comissao
            left join fetch r.unidade left join fetch r.cpfs where r.evento is null order by r.nome""")
    List<RegraDesconto> listarTodosModelos();

    @Query("""
            select count(r) > 0 from RegraDesconto r where r.evento.id = :eventoId
            and upper(r.codigoCupom) = upper(:cupom) and (:id is null or r.id <> :id)""")
    boolean cupomEmUso(@Param("eventoId") Long eventoId, @Param("cupom") String cupom, @Param("id") Long id);
}

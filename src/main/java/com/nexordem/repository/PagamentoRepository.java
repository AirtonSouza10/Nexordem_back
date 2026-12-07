package com.nexordem.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.Pagamento;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    List<Pagamento> findByInscricaoIdOrderByCriadoEmDescIdDesc(Long inscricaoId);

    @Query("select p from Pagamento p join fetch p.inscricao i where i.evento.id = :eventoId")
    List<Pagamento> doEvento(@Param("eventoId") Long eventoId);

    /** Por evento da lista: soma dos pagamentos confirmados. */
    @Query("""
            select p.inscricao.evento.id, sum(p.valor) from Pagamento p where p.inscricao.evento.id in :ids
            and p.status = com.nexordem.enumerator.StatusPagamento.CONFIRMADO group by p.inscricao.evento.id""")
    List<Object[]> somarConfirmadosPorEventos(@Param("ids") Collection<Long> ids);
}

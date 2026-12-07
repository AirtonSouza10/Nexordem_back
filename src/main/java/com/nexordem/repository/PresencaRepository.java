package com.nexordem.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.Presenca;

public interface PresencaRepository extends JpaRepository<Presenca, Long> {

    Optional<Presenca> findByInscricaoIdAndSessaoId(Long inscricaoId, Long sessaoId);

    Optional<Presenca> findByInscricaoIdAndSessaoIsNull(Long inscricaoId);

    /** Presenca da inscricao na sessao (sessaoId nulo = evento todo). */
    default Optional<Presenca> daSessao(Long inscricaoId, Long sessaoId) {
        return sessaoId == null ? findByInscricaoIdAndSessaoIsNull(inscricaoId)
                : findByInscricaoIdAndSessaoId(inscricaoId, sessaoId);
    }

    @Query("select p from Presenca p left join fetch p.registradoPor where p.inscricao.id in :inscricoes")
    List<Presenca> dasInscricoes(@Param("inscricoes") Collection<Long> inscricoes);

    /** Presentes por sessao (chave nula = evento todo), contando so inscricoes confirmadas. */
    @Query("""
            select p.sessao.id, count(p) from Presenca p where p.inscricao.evento.id = :eventoId
            and p.inscricao.status = com.nexordem.enumerator.StatusInscricao.CONFIRMADA group by p.sessao.id""")
    List<Object[]> contarPorSessao(@Param("eventoId") Long eventoId);

    boolean existsBySessaoId(Long sessaoId);

    @Query("select p from Presenca p join fetch p.inscricao i where p.id = :id and i.evento.id = :eventoId")
    Optional<Presenca> doEvento(@Param("id") Long id, @Param("eventoId") Long eventoId);
}

package com.nexordem.repository;

import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.EquipeEvento;
import com.nexordem.enumerator.FuncaoEquipe;

public interface EquipeEventoRepository extends JpaRepository<EquipeEvento, Long> {

    @Query("""
            select e from EquipeEvento e join fetch e.pessoa p join fetch p.tipo
            left join fetch e.sessao left join fetch e.usuario left join fetch e.foto
            where e.evento.id = :eventoId order by e.ordem, p.nomeCompleto, e.id""")
    List<EquipeEvento> listarDoEvento(@Param("eventoId") Long eventoId);

    @Query("select distinct e.funcao from EquipeEvento e where e.evento.id = :eventoId and e.usuario.id = :usuarioId")
    Set<FuncaoEquipe> funcoesDoUsuario(@Param("eventoId") Long eventoId, @Param("usuarioId") Long usuarioId);

    @Query("""
            select count(e) > 0 from EquipeEvento e where e.evento.id = :eventoId and e.pessoa.id = :pessoaId
            and e.funcao = :funcao and ((:sessaoId is null and e.sessao is null) or e.sessao.id = :sessaoId)
            and (:id is null or e.id <> :id)""")
    boolean existeDuplicado(@Param("eventoId") Long eventoId, @Param("pessoaId") Long pessoaId,
            @Param("funcao") FuncaoEquipe funcao, @Param("sessaoId") Long sessaoId, @Param("id") Long id);

    long countByEventoId(Long eventoId);
}

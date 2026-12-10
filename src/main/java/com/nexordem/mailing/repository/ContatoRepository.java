package com.nexordem.mailing.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.Contato;

public interface ContatoRepository extends JpaRepository<Contato, Long>, JpaSpecificationExecutor<Contato> {

    Optional<Contato> findByUnidadeIdAndEmailNormalizado(Long unidadeId, String emailNormalizado);

    List<Contato> findByUnidadeIdAndEmailNormalizadoIn(Long unidadeId, Collection<String> emails);

    boolean existsByUnidadeIdAndEmailNormalizadoAndIdNot(Long unidadeId, String emailNormalizado, Long id);

    long countByCategoriaId(Long categoriaId);

    List<Contato> findByEmailNormalizado(String emailNormalizado);

    /** Contatos das categorias, com a categoria (destinatarios da campanha). */
    @Query("select c from Contato c join fetch c.categoria where c.unidadeId = :unidadeId and c.categoria.id in :categorias order by c.id")
    List<Contato> dasCategorias(@Param("unidadeId") Long unidadeId, @Param("categorias") Collection<Long> categorias);

    @Query("select c from Contato c join fetch c.categoria where c.unidadeId = :unidadeId and c.id in :ids order by c.id")
    List<Contato> escolhidos(@Param("unidadeId") Long unidadeId, @Param("ids") Collection<Long> ids);

    @Modifying
    @Query("update Contato c set c.categoria.id = :destino, c.atualizadoEm = CURRENT_TIMESTAMP where c.categoria.id = :origem")
    int moverTodos(@Param("origem") Long origem, @Param("destino") Long destino);

    List<Contato> findByIdInAndUnidadeId(Collection<Long> ids, Long unidadeId);

    List<Contato> findByUnidadeIdAndPessoaIdIn(Long unidadeId, Collection<Long> pessoaIds);

    /** Chaves dos campos extras usadas na unidade (viram variaveis {{contato.chave}}). */
    @Query(value = """
            select distinct k from mailing_contato c, jsonb_object_keys(c.campos_extras) k
            where c.unidade_id = :unidadeId order by k limit 100
            """, nativeQuery = true)
    List<String> chavesExtras(@org.springframework.data.repository.query.Param("unidadeId") Long unidadeId);
}

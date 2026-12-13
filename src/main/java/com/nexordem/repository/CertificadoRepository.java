package com.nexordem.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.entidade.Certificado;
import com.nexordem.enumerator.StatusCertificado;

public interface CertificadoRepository extends JpaRepository<Certificado, Long> {

    @Query("""
            select c from Certificado c join fetch c.evento e join fetch e.unidade left join fetch e.comissao
            where c.codigoValidacao = :codigo""")
    Optional<Certificado> porCodigo(@Param("codigo") String codigo);

    @Query("select c from Certificado c where c.evento.id = :eventoId and c.status = :status order by c.nomeImpresso")
    List<Certificado> doEvento(@Param("eventoId") Long eventoId, @Param("status") StatusCertificado status);

    Optional<Certificado> findByInscricaoIdAndStatus(Long inscricaoId, StatusCertificado status);

    Optional<Certificado> findByEquipeIdAndStatus(Long equipeId, StatusCertificado status);

    boolean existsByCodigoValidacao(String codigo);

    /** Certificados validos da pessoa no evento (participante e equipe). */
    @Query("""
            select c from Certificado c where c.evento.id = :eventoId and c.pessoa.id = :pessoaId
            and c.status = com.nexordem.enumerator.StatusCertificado.VALIDO order by c.tipo, c.id""")
    List<Certificado> validosDaPessoa(@Param("eventoId") Long eventoId, @Param("pessoaId") Long pessoaId);

    @Query("select c from Certificado c where c.id in :ids and c.evento.id = :eventoId")
    List<Certificado> porIds(@Param("eventoId") Long eventoId, @Param("ids") Collection<Long> ids);

    @Query("select count(c) from Certificado c where c.evento.id = :eventoId and c.status = :status")
    long contar(@Param("eventoId") Long eventoId, @Param("status") StatusCertificado status);

    /** Todos do evento (qualquer situacao), mais recentes primeiro. */
    @Query("select c from Certificado c where c.evento.id = :eventoId order by c.id desc")
    List<Certificado> todosDoEvento(@Param("eventoId") Long eventoId);

    long countByInscricaoId(Long inscricaoId);

    long countByInscricaoIdAndPosseComissaoIdIsNull(Long inscricaoId);

    long countByInscricaoIdAndPosseComissaoId(Long inscricaoId, Long posseComissaoId);

    boolean existsByInscricaoIdAndPosseComissaoIdAndStatus(Long inscricaoId, Long posseComissaoId,
            StatusCertificado status);

    boolean existsByInscricaoIdAndPosseComissaoIdIsNullAndStatus(Long inscricaoId, StatusCertificado status);

    long countByEquipeId(Long equipeId);
}

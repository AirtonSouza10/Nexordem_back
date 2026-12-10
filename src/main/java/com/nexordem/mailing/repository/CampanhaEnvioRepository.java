package com.nexordem.mailing.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nexordem.mailing.entidade.CampanhaEnvio;
import com.nexordem.mailing.enumerator.StatusEnvioCampanha;

public interface CampanhaEnvioRepository extends JpaRepository<CampanhaEnvio, Long> {

    java.util.Optional<CampanhaEnvio> findByTokenRastreio(String token);

    List<CampanhaEnvio> findByContatoId(Long contatoId);

    /** Direitos do titular: tira os dados pessoais das mensagens ja enviadas a ele. */
    @Modifying
    @Query(value = """
            update email_mensagem m set destinatario = :anonimo, nome_destinatario = null,
              corpo_html = '[removido a pedido do titular]', cabecalhos = null, atualizado_em = now()
            from mailing_campanha_envio e where e.email_mensagem_id = m.id and e.id = :envioId""", nativeQuery = true)
    int anonimizarMensagem(@Param("envioId") Long envioId, @Param("anonimo") String anonimo);

    @Query("""
            select e from CampanhaEnvio e where e.campanhaId = :campanhaId
            and (:status is null or e.status = :status)
            and (:termo = '' or lower(e.email) like concat('%', :termo, '%') or lower(e.nome) like concat('%', :termo, '%'))
            and (:interacao = ''
              or (:interacao = 'ABRIU' and e.abertoEm is not null)
              or (:interacao = 'CLICOU' and e.clicadoEm is not null)
              or (:interacao = 'NAO_ABRIU' and e.abertoEm is null
                  and e.status = com.nexordem.mailing.enumerator.StatusEnvioCampanha.ENVIADO)
              or (:interacao = 'DESCADASTROU' and e.descadastradoEm is not null)
              or (:interacao = 'BOUNCE' and e.bounceEm is not null))""")
    Page<CampanhaEnvio> buscar(@Param("campanhaId") Long campanhaId, @Param("status") StatusEnvioCampanha status,
            @Param("termo") String termo, @Param("interacao") String interacao, Pageable pageable);

    @Query("select e.status, count(e) from CampanhaEnvio e where e.campanhaId = :campanhaId group by e.status")
    List<Object[]> contarPorStatus(@Param("campanhaId") Long campanhaId);

    /** Proximos que ainda nao entraram na fila de e-mails, travados para este processo. */
    @Query(value = """
            select id from mailing_campanha_envio
            where campanha_id = :campanhaId and status = 'PENDENTE' and email_mensagem_id is null
            order by id limit :quantidade
            for update skip locked""", nativeQuery = true)
    List<Long> proximos(@Param("campanhaId") Long campanhaId, @Param("quantidade") int quantidade);

    /** Mensagens das campanhas da unidade que ja estao na fila esperando o SMTP. */
    @Query(value = """
            select count(*) from mailing_campanha_envio e join mailing_campanha c on c.id = e.campanha_id
            where c.unidade_id = :unidadeId and e.status = 'PENDENTE' and e.email_mensagem_id is not null""",
            nativeQuery = true)
    long naFila(@Param("unidadeId") Long unidadeId);

    /** Copia o resultado da fila de e-mails (enviado ou falha definitiva) para os destinatarios. */
    @Modifying
    @Query(value = """
            update mailing_campanha_envio e set
              status = case when m.status = 'ENVIADO' then 'ENVIADO' else 'FALHA' end,
              enviado_em = m.enviado_em, tentativas = m.tentativas, erro = m.erro, atualizado_em = now()
            from email_mensagem m
            where e.email_mensagem_id = m.id and e.status = 'PENDENTE' and m.status in ('ENVIADO', 'FALHA')""",
            nativeQuery = true)
    int sincronizar();

    /** Pausa/cancelamento: tira da fila o que ainda nao comecou a ser enviado. */
    @Modifying
    @Query(value = """
            update email_mensagem set status = 'CANCELADO', atualizado_em = now()
            where status = 'PENDENTE' and id in (
              select email_mensagem_id from mailing_campanha_envio
              where campanha_id = :campanhaId and status = 'PENDENTE' and email_mensagem_id is not null)""",
            nativeQuery = true)
    int tirarDaFila(@Param("campanhaId") Long campanhaId);

    /** Destinatarios cuja mensagem foi tirada da fila voltam a esperar a vez (serao montados de novo). */
    @Modifying
    @Query(value = """
            update mailing_campanha_envio e set email_mensagem_id = null, atualizado_em = now()
            from email_mensagem m
            where e.email_mensagem_id = m.id and e.campanha_id = :campanhaId and e.status = 'PENDENTE'
            and m.status = 'CANCELADO'""", nativeQuery = true)
    int desvincularCancelados(@Param("campanhaId") Long campanhaId);

    @Modifying
    @Query(value = """
            update mailing_campanha_envio set status = 'CANCELADO', atualizado_em = now()
            where campanha_id = :campanhaId and status = 'PENDENTE' and email_mensagem_id is null""",
            nativeQuery = true)
    int cancelarPendentes(@Param("campanhaId") Long campanhaId);

    /** Contatos que receberam e nao interagiram (para o reenvio a quem nao abriu). */
    @Query("""
            select e.contatoId from CampanhaEnvio e where e.campanhaId = :campanhaId and e.contatoId is not null
            and e.status = com.nexordem.mailing.enumerator.StatusEnvioCampanha.ENVIADO and e.abertoEm is null
            and e.clicadoEm is null and e.descadastradoEm is null and e.bounceEm is null order by e.id""")
    List<Long> naoAbriram(@Param("campanhaId") Long campanhaId);
}

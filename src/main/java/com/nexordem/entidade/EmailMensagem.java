package com.nexordem.entidade;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.enumerator.StatusEmail;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Um e-mail na fila (um destinatario). O corpo ja vem renderizado; o envio so monta a mensagem. */
@Entity
@Table(name = "email_mensagem")
@Getter
@Setter
@NoArgsConstructor
public class EmailMensagem extends EntidadeBase {

    @Column(name = "evento_id")
    private Long eventoId;

    /** Unidade dona da mensagem (mailing). */
    @Column(name = "unidade_id")
    private Long unidadeId;

    /** Campanha que gerou o e-mail (nulo nos automaticos). */
    @Column(name = "envio_id")
    private Long envioId;

    @Column(name = "inscricao_id")
    private Long inscricaoId;

    @Column(name = "pessoa_id")
    private Long pessoaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FinalidadeEmail finalidade;

    @Column(nullable = false, length = 150)
    private String destinatario;

    @Column(name = "nome_destinatario", length = 200)
    private String nomeDestinatario;

    @Column(nullable = false, length = 250)
    private String assunto;

    @Column(name = "corpo_html", nullable = false, columnDefinition = "text")
    private String corpoHtml;

    /** JSON: [{"tipo":"QRCODE","valor":"EVT-..."}] (imagens embutidas e, depois, arquivos). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String anexos;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private StatusEmail status = StatusEmail.PENDENTE;

    @Column(nullable = false)
    private int tentativas;

    @Column(name = "proxima_tentativa_em", nullable = false)
    private LocalDateTime proximaTentativaEm = LocalDateTime.now();

    @Column(length = 500)
    private String erro;

    @Column(name = "enviado_em")
    private LocalDateTime enviadoEm;

    /** Evita repetir o mesmo e-mail automatico (ex.: CONFIRMACAO:15:2026-12-07T10:00). */
    @Column(length = 150, unique = true)
    private String chave;

    /** Nome de exibicao do remetente (campanhas do mailing); nulo = o do sistema. */
    @Column(name = "remetente_nome", length = 120)
    private String remetenteNome;

    @Column(name = "responder_para", length = 150)
    private String responderPara;

    /** Endereco do remetente (verificado); nulo = o do sistema. */
    @Column(name = "remetente_email", length = 150)
    private String remetenteEmail;

    /** Cabecalhos extras (List-Unsubscribe, Message-ID...), em JSON. */
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String cabecalhos;
}

package com.nexordem.entidade;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.enumerator.StatusEnvioEmail;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Campanha de e-mail de um evento. O texto fica guardado como foi escrito (com variaveis); cada destinatario
 * vira um {@link EmailMensagem} quando o envio comeca (na hora ou no horario agendado).
 */
@Entity
@Table(name = "envio_email")
@Getter
@Setter
@NoArgsConstructor
public class EnvioEmail extends EntidadeBase {

    @Column(name = "evento_id", nullable = false)
    private Long eventoId;

    @Column(name = "modelo_id")
    private Long modeloId;

    @Column(nullable = false, length = 200)
    private String assunto;

    @Column(name = "corpo_html", nullable = false, columnDefinition = "text")
    private String corpoHtml;

    /** Feita no editor visual: corpoHtml e o documento completo (sem o layout padrao). */
    @Column(nullable = false)
    private boolean visual;

    /** Estado do editor visual, para reabrir. */
    @Column(name = "editor_json", columnDefinition = "text")
    private String editorJson;

    @Column(name = "pre_header", length = 250)
    private String preHeader;

    /** Template da galeria usado como ponto de partida. */
    @Column(name = "template_id")
    private Long templateId;

    /** JSON do {@code FiltroDestinatariosDTO}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String filtro;

    @Column(name = "anexar_certificado", nullable = false)
    private boolean anexarCertificado;

    /** JSON: lista de ids (UUID) de arquivos. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "anexos_extras", columnDefinition = "jsonb")
    private String anexosExtras;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private StatusEnvioEmail status;

    @Column(name = "agendado_para")
    private LocalDateTime agendadoPara;

    @Column(name = "total_destinatarios", nullable = false)
    private int totalDestinatarios;

    /** JSON: [{"nome":"...","motivo":"..."}] de quem ficou de fora quando o envio comecou. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String ignorados;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "iniciado_em")
    private LocalDateTime iniciadoEm;

    @Column(name = "concluido_em")
    private LocalDateTime concluidoEm;
}

package com.nexordem.mailing.entidade;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.nexordem.entidade.EntidadeBase;
import com.nexordem.mailing.enumerator.StatusCampanha;
import com.nexordem.mailing.enumerator.TipoDestinatario;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Campanha de e-mail do mailing. Os destinatarios so sao congelados (CampanhaEnvio) no disparo. */
@Entity
@Table(name = "mailing_campanha")
@Getter
@Setter
@NoArgsConstructor
public class CampanhaMailing extends EntidadeBase {

    @Column(name = "unidade_id", nullable = false)
    private Long unidadeId;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 250)
    private String assunto;

    @Column(name = "pre_header", length = 250)
    private String preHeader;

    @Column(name = "remetente_nome", length = 120)
    private String remetenteNome;

    @Column(name = "remetente_email", length = 150)
    private String remetenteEmail;

    @Column(name = "responder_para", length = 150)
    private String responderPara;

    @Column(name = "template_origem_id")
    private Long templateOrigemId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conteudo_json", columnDefinition = "jsonb")
    private String conteudoJson;

    @Column(columnDefinition = "text")
    private String mjml;

    @Column(name = "html_compilado", columnDefinition = "text")
    private String htmlCompilado;

    @Column(name = "texto_plano", columnDefinition = "text")
    private String textoPlano;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_destinatario", nullable = false, length = 15)
    private TipoDestinatario tipoDestinatario = TipoDestinatario.CATEGORIAS;

    @ElementCollection
    @CollectionTable(name = "mailing_campanha_categoria", joinColumns = @JoinColumn(name = "campanha_id"))
    @Column(name = "categoria_id")
    private Set<Long> categoriaIds = new LinkedHashSet<>();

    @ElementCollection
    @CollectionTable(name = "mailing_campanha_contato", joinColumns = @JoinColumn(name = "campanha_id"))
    @Column(name = "contato_id")
    private Set<Long> contatoIds = new LinkedHashSet<>();

    @Column(name = "email_avulso", length = 150)
    private String emailAvulso;

    @Column(name = "nome_avulso", length = 200)
    private String nomeAvulso;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private StatusCampanha status = StatusCampanha.RASCUNHO;

    @Column(name = "agendada_para")
    private LocalDateTime agendadaPara;

    @Column(name = "rastrear_aberturas", nullable = false)
    private boolean rastrearAberturas;

    @Column(name = "rastrear_cliques", nullable = false)
    private boolean rastrearCliques;

    @Column(name = "total_destinatarios", nullable = false)
    private int totalDestinatarios;

    @Column(name = "total_enviados", nullable = false)
    private int totalEnviados;

    @Column(name = "total_falhas", nullable = false)
    private int totalFalhas;

    @Column(name = "total_ignorados", nullable = false)
    private int totalIgnorados;

    @Column(name = "total_aberturas", nullable = false)
    private int totalAberturas;

    @Column(name = "total_cliques", nullable = false)
    private int totalCliques;

    @Column(name = "total_descadastros", nullable = false)
    private int totalDescadastros;

    @Column(name = "iniciada_em")
    private LocalDateTime iniciadaEm;

    @Column(name = "pausada_em")
    private LocalDateTime pausadaEm;

    @Column(name = "concluida_em")
    private LocalDateTime concluidaEm;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "atualizado_por")
    private Long atualizadoPor;
}

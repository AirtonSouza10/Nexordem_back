package com.nexordem.entidade;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Metadados de um arquivo enviado; o conteudo fica no storage (chave). */
@Entity
@Table(name = "arquivo")
@Getter
@Setter
@NoArgsConstructor
public class Arquivo {

    @Id
    private UUID id;

    @Column(name = "nome_original", nullable = false, length = 255)
    private String nomeOriginal;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(nullable = false)
    private long tamanho;

    @Column(nullable = false, length = 300)
    private String chave;

    @Column(name = "hash_sha256", nullable = false, length = 64, columnDefinition = "bpchar(64)")
    private String hashSha256;

    /** Publico = pode ser servido sem login (banner, foto de palestrante). */
    @Column(nullable = false)
    private boolean publico;

    @Column(name = "criado_por")
    private Long criadoPor;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @PrePersist
    void aoCriar() {
        criadoEm = LocalDateTime.now();
    }
}

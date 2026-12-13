package com.nexordem.entidade;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.nexordem.enumerator.PapelPlataforma;
import com.nexordem.enumerator.Perfil;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Usuario do sistema. Implementa UserDetails, como no JWTSpring3; o login e o e-mail.
 */
@Entity
@Table(name = "usuario")
@Getter
@Setter
@NoArgsConstructor
public class Usuario extends EntidadeBase implements UserDetails {

    private static final long serialVersionUID = 1L;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(nullable = false, length = 150, unique = true)
    private String email;

    @Column(name = "senha_hash", nullable = false, length = 100)
    private String senhaHash;

    /**
     * Perfil unico de antes do hub. Continua gravado (para a volta da V35) e equivale ao perfil no sistema
     * GESTAO_COMISSOES_EVENTOS; nao decide mais o acesso. Alterar por {@link #setPerfil(Perfil)} mantem papel e
     * acesso ao sistema sincronizados.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Perfil perfil;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PapelPlataforma papel;

    /** Sistemas que o usuario (MEMBRO) recebeu, por id do sistema. O administrador da empresa nao precisa. */
    @ElementCollection(fetch = FetchType.EAGER)
    @org.hibernate.annotations.BatchSize(size = 50)
    @CollectionTable(name = "usuario_sistema", joinColumns = @JoinColumn(name = "usuario_id"))
    @MapKeyColumn(name = "sistema_id")
    private Map<Long, AcessoSistema> acessos = new HashMap<>();

    /**
     * Perfil do usuario no sistema da requisicao em andamento, calculado do banco pelo SecurityFilter. Vale so
     * para o usuario logado; nos demais fica nulo.
     */
    @Transient
    private transient Perfil perfilNaRequisicao;

    @Column(nullable = false)
    private boolean ativo = true;

    /** Empresa do usuario. Nula somente para o ADMIN_MASTER (dono da plataforma). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empresa_id")
    private Empresa empresa;

    /** JSON com as preferencias de interface ({@link com.nexordem.dto.PreferenciasUsuarioDTO}). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String preferencias = "{}";

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "usuario_unidade",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "unidade_id"))
    private Set<Unidade> unidades = new HashSet<>();

    /**
     * Perfil que decide o acesso: no usuario logado, o perfil no sistema da requisicao (lido do banco a cada
     * requisicao); nos demais, o perfil gravado.
     */
    public Perfil getPerfil() {
        return perfilNaRequisicao != null ? perfilNaRequisicao : perfil;
    }

    /** Perfil gravado, sem o calculo por requisicao. */
    public Perfil getPerfilGravado() {
        return perfil;
    }

    /**
     * Grava o perfil e sincroniza o papel e o acesso ao sistema atual (GESTAO_COMISSOES_EVENTOS): o membro recebe o
     * sistema com este perfil; administrador da empresa e master nao precisam do registro.
     */
    public void setPerfil(Perfil perfil) {
        this.perfil = perfil;
        if (perfil == null) {
            return;
        }
        this.papel = PapelPlataforma.doPerfil(perfil);
        if (papel == PapelPlataforma.MEMBRO) {
            acessos.put(Sistema.ID_GESTAO_COMISSOES_EVENTOS, new AcessoSistema(perfil.name(), true));
        } else {
            acessos.remove(Sistema.ID_GESTAO_COMISSOES_EVENTOS);
        }
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(getPerfil().getRole()));
    }

    @Override
    public String getPassword() {
        return senhaHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return ativo;
    }
}

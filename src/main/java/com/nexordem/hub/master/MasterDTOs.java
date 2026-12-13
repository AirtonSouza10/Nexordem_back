package com.nexordem.hub.master;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.SituacaoEmpresa;
import com.nexordem.enumerator.SituacaoLiberacao;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** DTOs do painel do administrador master. */
public final class MasterDTOs {

    private MasterDTOs() {
    }

    public record EmpresaResumo(Long id, String nome, String nomeExibicao, String slug, String cnpj,
            SituacaoEmpresa situacao, long usuarios, long unidades, List<String> sistemas, LocalDateTime criadoEm) {
    }

    public record Empresa(Long id, String nome, String nomeExibicao, String slug, String cnpj,
            SituacaoEmpresa situacao, long usuarios, long unidades, List<Liberacao> sistemas,
            List<Administrador> administradores, LocalDateTime criadoEm) {
    }

    public record EmpresaRequest(
            @NotBlank(message = "Informe a razão social") @Size(max = 150, message = "Máximo de 150 caracteres") String nome,
            @NotBlank(message = "Informe o nome de exibição") @Size(max = 100, message = "Máximo de 100 caracteres") String nomeExibicao,
            @NotBlank(message = "Informe o identificador") @Size(max = 60, message = "Máximo de 60 caracteres")
            @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "Use letras minúsculas, números e hífen (ex.: oab-sp)") String slug,
            @Pattern(regexp = "^$|^[0-9./-]{14,18}$", message = "CNPJ inválido") String cnpj) {
    }

    public record SituacaoRequest(@NotNull(message = "Informe a situação") SituacaoEmpresa situacao) {
    }

    /** Sistema do catalogo e a liberacao dele para a empresa (nula se nunca foi liberado). */
    public record Liberacao(String codigo, String nome, String icone, String cor, boolean liberado,
            SituacaoLiberacao situacao, LocalDate inicio, LocalDate fim, boolean vigente) {
    }

    public record LiberacaoRequest(LocalDate inicio, LocalDate fim) {
    }

    public record Administrador(Long id, String nome, String email, boolean ativo, LocalDateTime criadoEm) {
    }

    public record AdministradorRequest(
            @NotBlank(message = "Informe o nome") @Size(max = 150, message = "Máximo de 150 caracteres") String nome,
            @NotBlank(message = "Informe o e-mail") @Email(message = "E-mail inválido") @Size(max = 150) String email,
            @NotBlank(message = "Informe a senha inicial") @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres") String senha) {
    }

    public record SenhaRequest(
            @NotBlank(message = "Informe a nova senha") @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres") String senha) {
    }

    public record AtivoRequest(@NotNull(message = "Informe se fica ativo") Boolean ativo) {
    }

    public record Sistema(Long id, String codigo, String nome, String descricaoCurta, String descricaoLonga,
            String icone, String cor, String rotaEntrada, boolean ativo, boolean naLanding, int ordem, long empresas) {
    }

    public record SistemaRequest(
            @NotBlank(message = "Informe o nome") @Size(max = 100, message = "Máximo de 100 caracteres") String nome,
            @NotBlank(message = "Informe a descrição curta") @Size(max = 200, message = "Máximo de 200 caracteres") String descricaoCurta,
            @Size(max = 5000, message = "Máximo de 5000 caracteres") String descricaoLonga,
            @NotBlank(message = "Informe o ícone") @Size(max = 50) @Pattern(regexp = "^[a-z0-9_]+$", message = "Use o nome do ícone (ex.: event)") String icone,
            @NotBlank(message = "Informe a cor") @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Use a cor em hexadecimal (ex.: #0E7C66)") String cor,
            boolean ativo, boolean naLanding, int ordem) {
    }
}

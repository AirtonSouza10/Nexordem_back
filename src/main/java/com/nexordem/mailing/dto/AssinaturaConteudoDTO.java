package com.nexordem.mailing.dto;

import java.util.List;

import com.nexordem.mailing.enumerator.LayoutAssinatura;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Campos do mini-editor de assinatura. Imagens por URL (biblioteca de midias); tamanhos em px.
 *
 * @param usarLogoUnidade usa o logotipo da unidade no lugar da foto
 */
public record AssinaturaConteudoDTO(
        @NotBlank @Size(max = 120) String nome,
        @Size(max = 120) String cargo,
        @Size(max = 160) String organizacao,
        @Size(max = 40) String telefone,
        @Email @Size(max = 160) String email,
        @Size(max = 300) String site,
        @Size(max = 500) String fotoUrl,
        @Min(40) @Max(200) Integer fotoLargura,
        Boolean fotoRedonda,
        Boolean usarLogoUnidade,
        @Size(max = 8) List<@Valid RedeSocial> redes,
        @Size(max = 500) String bannerUrl,
        @Min(100) @Max(600) Integer bannerLargura,
        @Size(max = 500) String bannerLink,
        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Cor inválida (use #RRGGBB)") String corDestaque,
        LayoutAssinatura layout) {

    public record RedeSocial(
            @NotBlank @Pattern(regexp = "instagram|facebook|linkedin|youtube|x|whatsapp|tiktok",
                    message = "Rede social inválida") String rede,
            @NotBlank @Size(max = 300) String url) {
    }
}

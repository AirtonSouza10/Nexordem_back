package com.nexordem.hub.publico;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** DTOs da pagina publica do hub (catalogo de sistemas e contato comercial). */
public final class PublicoHubDTOs {

    private PublicoHubDTOs() {
    }

    /** Sistema na vitrine publica: so o que o master marcou para aparecer na landing. */
    public record SistemaPublico(String codigo, String nome, String descricaoCurta, String descricaoLonga,
            String icone, String cor) {
    }

    /**
     * Pedido de contato / demonstracao. {@code site} e a armadilha para robos (deve chegar vazio); {@code captcha}
     * so e exigido quando o Turnstile estiver configurado.
     */
    public record ContatoRequest(
            @NotBlank(message = "Informe o seu nome") @Size(max = 150, message = "Máximo de 150 caracteres") String nome,
            @NotBlank(message = "Informe o seu e-mail") @Email(message = "E-mail inválido") @Size(max = 150) String email,
            @Size(max = 30, message = "Máximo de 30 caracteres") String telefone,
            @Size(max = 150, message = "Máximo de 150 caracteres") String organizacao,
            @Size(max = 60) String sistema,
            @NotBlank(message = "Escreva a sua mensagem") @Size(max = 2000, message = "Máximo de 2000 caracteres") String mensagem,
            String site,
            String captcha) {
    }
}

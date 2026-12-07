package com.nexordem.certificado;

/**
 * Campo do modelo com imagem de fundo. Posicao e tamanho em % da pagina (0 a 100, a partir do canto superior
 * esquerdo), para nao depender da resolucao do fundo.
 *
 * @param conteudo texto com variaveis ({{participante.nome}}); usado nos campos de TEXTO
 * @param altura usada nas ASSINATURAS; o QR code e quadrado (lado = largura)
 * @param tamanho tamanho da fonte em pontos
 * @param cor #RRGGBB
 */
public record CampoPosicionado(Tipo tipo, String conteudo, double x, double y, double largura, double altura,
        Fonte fonte, double tamanho, String cor, Alinhamento alinhamento, boolean negrito, boolean italico) {

    public enum Tipo {
        TEXTO, QRCODE, ASSINATURAS
    }

    public enum Fonte {
        SERIF, SANS, MONO
    }

    public enum Alinhamento {
        ESQUERDA, CENTRO, DIREITA
    }
}

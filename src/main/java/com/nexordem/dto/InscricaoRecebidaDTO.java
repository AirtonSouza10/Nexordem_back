package com.nexordem.dto;

/** Resposta generica: nao revela se a pessoa ja tinha cadastro ou vinculo (protecao de dados). */
public record InscricaoRecebidaDTO(String mensagem) {

    public static final InscricaoRecebidaDTO PADRAO = new InscricaoRecebidaDTO(
            "Inscrição recebida! A gestão da unidade vai analisar seu pedido e entrar em contato.");
}

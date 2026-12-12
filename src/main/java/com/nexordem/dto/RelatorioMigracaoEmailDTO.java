package com.nexordem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.nexordem.enumerator.FinalidadeEmail;

/**
 * Relatorio da migracao dos modelos antigos de e-mail para os templates.
 *
 * @param simulacao true quando nada foi gravado (so mostra o que vai acontecer)
 */
public record RelatorioMigracaoEmailDTO(boolean simulacao, LocalDateTime geradoEm, int total, int aMigrar,
        int migrados, int substituidosPelaFabrica, int jaMigrados, int comDiferencas, int comVariaveisDesconhecidas,
        List<Item> itens) {

    /** O que acontece (ou aconteceu) com cada modelo antigo. */
    public enum Acao {
        /** Vira template (ou ja virou, nesta execucao). */
        MIGRAR,
        /** Modelo do sistema que nunca foi editado: o template de fabrica ja ocupa o lugar dele. */
        SUBSTITUIDO_PELA_FABRICA,
        /** Migrado antes. */
        JA_MIGRADO
    }

    /**
     * @param finalidades os e-mails do evento que o template cobre (um modelo antigo pode servir a varios)
     * @param padrao      o template vira o padrao da unidade (ou do sistema) nessas finalidades
     * @param identico    o e-mail renderizado com dados de exemplo sai com o mesmo texto, imagens e links
     * @param diferencas  o que muda no e-mail, quando nao sai identico
     */
    public record Item(Long modeloId, String nome, Long unidadeId, String unidadeNome, FinalidadeEmail finalidadeAntiga,
            List<String> finalidades, String escopo, boolean visual, boolean ativo, Acao acao, boolean padrao,
            boolean identico, List<String> diferencas, List<String> variaveisDesconhecidas, List<Long> templateIds,
            String observacao) {
    }
}

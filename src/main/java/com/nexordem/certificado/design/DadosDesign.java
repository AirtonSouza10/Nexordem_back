package com.nexordem.certificado.design;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import com.nexordem.logotipo.LogotiposImpressao;

/**
 * Tudo o que um certificado do editor visual precisa para ser desenhado: valores das variaveis, assinaturas,
 * logotipos, programacao, fontes enviadas pela unidade e o acesso aos arquivos do sistema.
 *
 * @param valores variaveis (texto puro; o render escapa)
 * @param assinaturas assinaturas configuradas (imagem pode ser nula)
 * @param logotipos logotipos da unidade (nulo = sem logotipos)
 * @param programacao linhas [data, atividade, carga]
 * @param fontes fontes enviadas pela unidade que podem aparecer no design
 * @param arquivos busca um arquivo do sistema (o chamador ja conferiu o acesso; pode guardar em cache no lote)
 */
public record DadosDesign(Map<String, String> valores, List<Assinatura> assinaturas,
        LogotiposImpressao.Conjunto logotipos, List<String[]> programacao, List<Fonte> fontes,
        Function<UUID, ChromiumCertificados.Recurso> arquivos) {

    public record Assinatura(String nome, String cargo, ChromiumCertificados.Recurso imagem) {
    }

    /** Arquivo de uma fonte enviada (familia, peso 100..900, estilo normal|italic). */
    public record Fonte(Long id, String familia, int peso, String estilo,
            java.util.function.Supplier<ChromiumCertificados.Recurso> arquivo) {
    }

    public DadosDesign {
        valores = valores == null ? Map.of() : valores;
        assinaturas = assinaturas == null ? List.of() : assinaturas;
        programacao = programacao == null ? List.of() : programacao;
        fontes = fontes == null ? List.of() : fontes;
        arquivos = arquivos == null ? id -> null : arquivos;
    }

    public java.util.Set<String> familiasEnviadas() {
        return fontes.stream().map(Fonte::familia).collect(java.util.stream.Collectors.toSet());
    }
}

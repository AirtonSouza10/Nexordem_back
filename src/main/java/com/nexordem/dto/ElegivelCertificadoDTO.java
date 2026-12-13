package com.nexordem.dto;

import com.nexordem.enumerator.TipoCertificado;

/**
 * Pessoa que pode receber certificado no evento (inscrito confirmado ou integrante da equipe), com o
 * certificado atual (valido ou o ultimo revogado), se houver.
 */
public record ElegivelCertificadoDTO(TipoCertificado tipo, Long inscricaoId, Long equipeId, Long pessoaId,
        String nome, String cpfMascarado, String email, String funcao, String atividade, Integer frequencia,
        int cargaHoraria, boolean elegivel, String motivo, CertificadoResumoDTO certificado, Long comissaoPosseId,
        String comissaoPosse, String pendencia) {

    /** Termo de posse de inscricao sem comissao escolhida (a tela oferece o atalho para escolher). */
    public static final String PENDENCIA_COMISSAO = "ESCOLHER_COMISSAO";
    /** Evento de posse: equipe sem modelo proprio (o termo e so para os empossados). */
    public static final String PENDENCIA_MODELO_EQUIPE = "MODELO_EQUIPE";
}

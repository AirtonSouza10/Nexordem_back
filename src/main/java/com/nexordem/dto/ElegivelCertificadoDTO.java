package com.nexordem.dto;

import com.nexordem.enumerator.TipoCertificado;

/**
 * Pessoa que pode receber certificado no evento (inscrito confirmado ou integrante da equipe), com o
 * certificado atual (valido ou o ultimo revogado), se houver.
 */
public record ElegivelCertificadoDTO(TipoCertificado tipo, Long inscricaoId, Long equipeId, Long pessoaId,
        String nome, String cpfMascarado, String email, String funcao, String atividade, Integer frequencia,
        int cargaHoraria, boolean elegivel, String motivo, CertificadoResumoDTO certificado) {
}

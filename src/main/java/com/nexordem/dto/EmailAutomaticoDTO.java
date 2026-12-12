package com.nexordem.dto;

import java.time.LocalDateTime;

import com.nexordem.enumerator.FinalidadeEmailEvento;
import com.nexordem.enumerator.OrigemTemplateEmail;

/**
 * Um e-mail do evento na aba "E-mails automaticos".
 * @param automatico   o sistema envia sozinho (os outros sao bases do envio manual)
 * @param ativo        ligado no evento
 * @param origem       de onde vem o template usado (nulo = nenhum: o e-mail nao sai)
 * @param templateId   id do template (ou do modelo antigo, na origem LEGADO)
 * @param personalizado ha um template so deste evento
 */
public record EmailAutomaticoDTO(FinalidadeEmailEvento finalidade, String rotulo, String descricao, boolean automatico,
        boolean ativo, OrigemTemplateEmail origem, String origemRotulo, Long templateId, String templateNome,
        String assunto, boolean personalizado, LocalDateTime atualizadoEm) {
}

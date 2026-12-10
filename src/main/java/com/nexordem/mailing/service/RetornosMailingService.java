package com.nexordem.mailing.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.mailing.entidade.CampanhaEnvio;
import com.nexordem.mailing.enumerator.MotivoSupressao;
import com.nexordem.mailing.repository.CampanhaEnvioRepository;
import com.nexordem.mailing.repository.CampanhaMailingRepository;
import com.nexordem.mailing.repository.ContatoRepository;

import lombok.RequiredArgsConstructor;

/**
 * Ponto de extensao para retornos do provedor de e-mail (bounces e reclamacoes de spam). Recebe pelo webhook
 * generico ({@code POST /api/v1/publico/mailing/retornos}); um leitor da caixa de retorno pode chamar
 * {@link #processar(Retorno)} do mesmo jeito. Bounce permanente e reclamacao: contato BOUNCE/DESCADASTRADO e
 * e-mail na supressao. Bounce temporario so e registrado (a fila ja tenta de novo).
 */
@Service
@RequiredArgsConstructor
public class RetornosMailingService {

    private static final Logger log = LoggerFactory.getLogger(RetornosMailingService.class);

    public enum Tipo {
        BOUNCE_PERMANENTE, BOUNCE_TEMPORARIO, RECLAMACAO
    }

    /**
     * @param token token do destinatario (do Message-ID ou do link), se o provedor devolver; sem ele, vale para
     *              todas as unidades em que o e-mail e contato
     */
    public record Retorno(Tipo tipo, String email, String token, String detalhe) {
    }

    private final CampanhaEnvioRepository envios;
    private final CampanhaMailingRepository campanhas;
    private final ContatoRepository contatos;
    private final SupressaoService supressao;

    /** @return em quantas unidades o e-mail foi bloqueado */
    @Transactional
    public int processar(Retorno r) {
        if (r == null || r.tipo() == null || r.email() == null || r.email().isBlank()) {
            return 0;
        }
        String email = EmailsMailing.normalizar(r.email());
        if (r.tipo() == Tipo.BOUNCE_TEMPORARIO) {
            log.info("Bounce temporario para {}: {}", email, r.detalhe());
            return 0;
        }
        Set<Long> unidades = new LinkedHashSet<>();
        CampanhaEnvio envio = r.token() == null ? null : envios.findByTokenRastreio(r.token()).orElse(null);
        if (envio != null && envio.getEmail().equals(email)) {
            campanhas.findById(envio.getCampanhaId()).ifPresent(c -> unidades.add(c.getUnidadeId()));
            if (r.tipo() == Tipo.BOUNCE_PERMANENTE) {
                envio.setErro(limitar("Devolvido: " + (r.detalhe() == null ? "endereço inexistente" : r.detalhe())));
                if (envio.getBounceEm() == null) {
                    envio.setBounceEm(java.time.LocalDateTime.now());
                }
            }
        } else {
            contatos.findByEmailNormalizado(email).forEach(c -> unidades.add(c.getUnidadeId()));
        }
        MotivoSupressao motivo = r.tipo() == Tipo.RECLAMACAO ? MotivoSupressao.RECLAMACAO : MotivoSupressao.BOUNCE;
        String obs = limitar((r.tipo() == Tipo.RECLAMACAO ? "Marcou como spam" : "Bounce permanente")
                + (r.detalhe() == null || r.detalhe().isBlank() ? "" : ": " + r.detalhe()));
        for (Long u : unidades) {
            supressao.suprimir(u, email, motivo, obs, null);
        }
        return unidades.size();
    }

    @Transactional
    public int processar(List<Retorno> lista) {
        return lista == null ? 0 : lista.stream().mapToInt(this::processar).sum();
    }

    private static String limitar(String s) {
        return s.length() > 300 ? s.substring(0, 300) : s;
    }
}

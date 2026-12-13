package com.nexordem.hub.publico;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import com.nexordem.entidade.EmailMensagem;
import com.nexordem.entidade.Sistema;
import com.nexordem.enumerator.FinalidadeEmail;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.SistemaRepository;
import com.nexordem.service.CaptchaService;
import com.nexordem.service.FilaEmailService;

/** Pagina publica do hub: vitrine de sistemas e pedidos de contato comercial. */
@Service
public class PublicoHubService {

    private static final Logger log = LoggerFactory.getLogger(PublicoHubService.class);

    private final SistemaRepository sistemas;
    private final ContatoComercialRepository contatos;
    private final CaptchaService captcha;
    private final FilaEmailService fila;
    private final String emailComercial;

    public PublicoHubService(SistemaRepository sistemas, ContatoComercialRepository contatos, CaptchaService captcha,
            FilaEmailService fila, @Value("${api.hub.contato.email:}") String emailComercial) {
        this.sistemas = sistemas;
        this.contatos = contatos;
        this.captcha = captcha;
        this.fila = fila;
        this.emailComercial = emailComercial == null ? "" : emailComercial.trim();
    }

    /** Sistemas ativos e marcados para a landing, na ordem do catalogo. */
    @Transactional(readOnly = true)
    public List<PublicoHubDTOs.SistemaPublico> sistemas() {
        return sistemas.findAllByOrderByOrdemAscNomeAsc().stream().filter(s -> s.isAtivo() && s.isNaLanding())
                .map(PublicoHubService::publico).toList();
    }

    @Transactional(readOnly = true)
    public PublicoHubDTOs.SistemaPublico sistema(String codigo) {
        return sistemas.findByCodigo(codigo).filter(s -> s.isAtivo() && s.isNaLanding())
                .map(PublicoHubService::publico)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Sistema", codigo));
    }

    /**
     * Grava o pedido e avisa o comercial por e-mail (HUB_CONTATO_EMAIL). Robo que preenche a armadilha recebe a
     * mesma resposta de sucesso, sem nada gravado.
     */
    @Transactional
    public void registrarContato(PublicoHubDTOs.ContatoRequest dto, String ip) {
        if (dto.site() != null && !dto.site().isBlank()) {
            log.info("Contato comercial descartado (armadilha preenchida), ip={}", ip);
            return;
        }
        captcha.verificar(dto.captcha(), ip);
        ContatoComercial c = new ContatoComercial();
        c.setNome(dto.nome().trim());
        c.setEmail(dto.email().trim().toLowerCase());
        c.setTelefone(vazioParaNulo(dto.telefone()));
        c.setOrganizacao(vazioParaNulo(dto.organizacao()));
        c.setSistemaCodigo(sistemas.findByCodigo(dto.sistema() == null ? "" : dto.sistema())
                .map(Sistema::getCodigo).orElse(null));
        c.setMensagem(dto.mensagem().trim());
        c.setIp(ip);
        contatos.save(c);
        avisarComercial(c);
    }

    private void avisarComercial(ContatoComercial c) {
        if (emailComercial.isEmpty()) {
            log.warn("Contato comercial {} gravado sem aviso: HUB_CONTATO_EMAIL nao configurado", c.getId());
            return;
        }
        EmailMensagem m = new EmailMensagem();
        m.setFinalidade(FinalidadeEmail.COMUNICADO);
        m.setDestinatario(emailComercial);
        m.setNomeDestinatario("Comercial");
        m.setResponderPara(c.getEmail());
        m.setAssunto("Novo contato pela página: " + c.getNome());
        m.setCorpoHtml("""
                <html><body style="font-family:Arial,sans-serif;color:#0b1f3a;line-height:1.5">
                <p>Novo pedido de contato pela página pública.</p>
                <table cellpadding="4">
                <tr><td><strong>Nome</strong></td><td>%s</td></tr>
                <tr><td><strong>E-mail</strong></td><td>%s</td></tr>
                <tr><td><strong>Telefone</strong></td><td>%s</td></tr>
                <tr><td><strong>Organização</strong></td><td>%s</td></tr>
                <tr><td><strong>Sistema de interesse</strong></td><td>%s</td></tr>
                </table>
                <p><strong>Mensagem</strong></p>
                <p style="white-space:pre-wrap">%s</p>
                </body></html>""".formatted(esc(c.getNome()), esc(c.getEmail()), esc(c.getTelefone()),
                esc(c.getOrganizacao()), esc(c.getSistemaCodigo()), esc(c.getMensagem())));
        fila.enfileirar(m, List.of());
    }

    private static PublicoHubDTOs.SistemaPublico publico(Sistema s) {
        return new PublicoHubDTOs.SistemaPublico(s.getCodigo(), s.getNome(), s.getDescricaoCurta(),
                s.getDescricaoLonga(), s.getIcone(), s.getCor());
    }

    private static String vazioParaNulo(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String esc(String v) {
        return v == null ? "-" : HtmlUtils.htmlEscape(v);
    }
}

package com.nexordem.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.hub.EmpresaDaUnidade;
import com.nexordem.repository.EventoRepository;
import com.nexordem.dto.DescadastroDTO;
import com.nexordem.entidade.EmailDescadastrado;
import com.nexordem.entidade.EmailMensagem;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.repository.EmailDescadastradoRepository;
import com.nexordem.repository.EmailMensagemRepository;

/**
 * Descadastro de comunicados (LGPD). O link de cada e-mail de campanha leva o id da mensagem assinado (HMAC),
 * entao nao expoe o endereco na URL e nao precisa de tabela de tokens.
 */
@Service
public class DescadastroService {

    private final EmailDescadastradoRepository repository;
    private final EmailMensagemRepository mensagens;
    private final EventoRepository eventos;
    private final EmpresaDaUnidade empresaDaUnidade;
    private final byte[] segredo;
    private final String frontUrl;

    public DescadastroService(EmailDescadastradoRepository repository, EmailMensagemRepository mensagens,
            EventoRepository eventos, EmpresaDaUnidade empresaDaUnidade, @Value("${api.security.token.secret:}") String segredo,
            @Value("${api.front.url:http://localhost:4200}") String frontUrl) {
        this.repository = repository;
        this.mensagens = mensagens;
        this.eventos = eventos;
        this.empresaDaUnidade = empresaDaUnidade;
        this.segredo = ("descadastro:" + segredo).getBytes(StandardCharsets.UTF_8);
        this.frontUrl = frontUrl;
    }

    public String link(Long mensagemId) {
        return frontUrl + "/descadastro/" + token(mensagemId);
    }

    String token(Long mensagemId) {
        return mensagemId + "." + assinatura(mensagemId);
    }

    @Transactional(readOnly = true)
    public DescadastroDTO consultar(String token) {
        Destino d = destino(token);
        return new DescadastroDTO(mascarar(d.email()), repository.existsById(d.chave()));
    }

    @Transactional
    public DescadastroDTO descadastrar(String token) {
        Destino d = destino(token);
        if (!repository.existsById(d.chave())) {
            repository.save(new EmailDescadastrado(d.empresaId(), d.email()));
        }
        return new DescadastroDTO(mascarar(d.email()), true);
    }

    /** Os enderecos da lista que pediram para nao receber comunicados da empresa (em minusculas). */
    @Transactional(readOnly = true)
    public Set<String> descadastrados(Long empresaId, Collection<String> emails) {
        Set<EmailDescadastrado.Chave> chaves = emails.stream().map(DescadastroService::normalizar)
                .map(e -> new EmailDescadastrado.Chave(empresaId, e)).collect(Collectors.toSet());
        return repository.findAllById(chaves).stream().map(EmailDescadastrado::getEmail)
                .collect(Collectors.toSet());
    }

    /** E-mail de destino e empresa que enviou a mensagem do link. */
    private record Destino(Long empresaId, String email) {
        EmailDescadastrado.Chave chave() {
            return new EmailDescadastrado.Chave(empresaId, email);
        }
    }

    public static String normalizar(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private Destino destino(String token) {
        int ponto = token == null ? -1 : token.indexOf('.');
        if (ponto <= 0) {
            throw new RecursoNaoEncontradoException("Link de descadastro", token);
        }
        Long id;
        try {
            id = Long.valueOf(token.substring(0, ponto));
        } catch (NumberFormatException e) {
            throw new RecursoNaoEncontradoException("Link de descadastro", token);
        }
        byte[] esperado = assinatura(id).getBytes(StandardCharsets.US_ASCII);
        byte[] recebido = token.substring(ponto + 1).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(esperado, recebido)) {
            throw new RecursoNaoEncontradoException("Link de descadastro", token);
        }
        EmailMensagem m = mensagens.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Link de descadastro", token));
        Long unidadeId = m.getUnidadeId() != null ? m.getUnidadeId()
                : m.getEventoId() == null ? null
                        : eventos.findById(m.getEventoId()).map(e -> e.getUnidade().getId()).orElse(null);
        if (unidadeId == null) {
            throw new RecursoNaoEncontradoException("Link de descadastro", token);
        }
        return new Destino(empresaDaUnidade.id(unidadeId), normalizar(m.getDestinatario()));
    }

    private String assinatura(Long id) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredo, "HmacSHA256"));
            byte[] h = mac.doFinal(String.valueOf(id).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(h, 18));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** maria.souza@exemplo.com -> m*********@exemplo.com */
    static String mascarar(String email) {
        int arroba = email.indexOf('@');
        if (arroba <= 1) {
            return email;
        }
        return email.charAt(0) + "*".repeat(Math.min(arroba - 1, 8)) + email.substring(arroba);
    }
}

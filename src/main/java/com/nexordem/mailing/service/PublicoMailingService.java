package com.nexordem.mailing.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.exceptions.NegocioException;
import com.nexordem.exceptions.RecursoNaoEncontradoException;
import com.nexordem.mailing.dto.DescadastroMailingDTO;
import com.nexordem.mailing.dto.VersaoWebDTO;
import com.nexordem.mailing.email.ContextoMailing;
import com.nexordem.variaveis.MotorVariaveis;
import com.nexordem.mailing.entidade.CampanhaEnvio;
import com.nexordem.mailing.entidade.CampanhaMailing;
import com.nexordem.mailing.entidade.CategoriaContato;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.enumerator.MotivoSupressao;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.repository.CampanhaEnvioRepository;
import com.nexordem.mailing.repository.CampanhaMailingRepository;
import com.nexordem.mailing.repository.CategoriaContatoRepository;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.repository.UnidadeRepository;
import com.nexordem.service.AuditoriaService;

import lombok.RequiredArgsConstructor;

/**
 * Paginas publicas dos links de cada e-mail de campanha (sem login): descadastro, preferencias e versao web. O
 * token e o do destinatario (32 bytes aleatorios), entao a URL nao expoe o endereco. O token "exemplo" e o dos
 * testes e previas: mostra a pagina sem alterar nada.
 */
@Service
@RequiredArgsConstructor
public class PublicoMailingService {

    public static final String TOKEN_EXEMPLO = "exemplo";

    private final com.nexordem.hub.EmpresaDaUnidade empresaDaUnidade;
    private final CampanhaEnvioRepository envios;
    private final CampanhaMailingRepository campanhas;
    private final ContatoRepository contatos;
    private final CategoriaContatoRepository categorias;
    private final UnidadeRepository unidades;
    private final SupressaoService supressao;
    private final ConfiguracaoMailingService configuracao;
    private final ContextoMailing contexto;
    private final AuditoriaService auditoria;

    private record Alvo(CampanhaEnvio envio, CampanhaMailing campanha, Contato contato) {
    }

    @Transactional(readOnly = true)
    public DescadastroMailingDTO consultar(String token) {
        if (TOKEN_EXEMPLO.equals(token)) {
            return new DescadastroMailingDTO(null, "Sua unidade", "m***@exemplo.com.br", false, true, null, List.of());
        }
        Alvo a = alvo(token);
        return dto(a);
    }

    /** "Nao quero mais receber e-mails desta unidade": contato descadastrado e e-mail na supressao, na hora. */
    @Transactional
    public DescadastroMailingDTO descadastrar(String token, String motivo) {
        if (TOKEN_EXEMPLO.equals(token)) {
            return consultar(token);
        }
        Alvo a = alvo(token);
        Long unidadeId = a.campanha().getUnidadeId();
        String m = motivo == null || motivo.isBlank() ? null : motivo.trim();
        supressao.suprimir(unidadeId, a.envio().getEmail(), MotivoSupressao.DESCADASTRO,
                "Pelo link do e-mail" + (m == null ? "" : ": " + m), null);
        if (a.contato() != null) {
            Contato c = a.contato();
            c.setStatus(StatusContato.DESCADASTRADO);
            if (c.getDescadastradoEm() == null) {
                c.setDescadastradoEm(LocalDateTime.now());
            }
            if (m != null) {
                c.setMotivoDescadastro(m.length() > 300 ? m.substring(0, 300) : m);
            }
        }
        if (a.envio().getDescadastradoEm() == null) {
            a.envio().setDescadastradoEm(LocalDateTime.now());
            a.campanha().setTotalDescadastros(a.campanha().getTotalDescadastros() + 1);
            com.nexordem.hub.EmpresaDaAcaoPublica.marcar(empresaDaUnidade.id(a.campanha().getUnidadeId()));
            auditoria.registrarComo(null, "MailingContato", a.contato() == null ? null : a.contato().getId(),
                    com.nexordem.enumerator.AcaoAuditoria.EDICAO, null,
                    java.util.Map.of("acao", "descadastro-pelo-link", "campanhaId", a.campanha().getId()));
        }
        return dto(a);
    }

    /** Pagina de preferencias: troca a categoria do contato (se a unidade permitir). */
    @Transactional
    public DescadastroMailingDTO trocarCategoria(String token, Long categoriaId) {
        if (TOKEN_EXEMPLO.equals(token)) {
            return consultar(token);
        }
        Alvo a = alvo(token);
        Contato c = a.contato();
        if (c == null || !configuracao.limites(a.campanha().getUnidadeId()).trocaCategoriaPermitida()) {
            throw new NegocioException("PREFERENCIAS_INDISPONIVEIS", "Esta unidade não permite trocar a área de interesse.");
        }
        if (c.getStatus() != StatusContato.ATIVO) {
            throw new NegocioException("CONTATO_INATIVO", "Este e-mail não recebe mais as comunicações da unidade.");
        }
        CategoriaContato nova = categorias.findById(categoriaId)
                .filter(x -> x.getUnidadeId().equals(c.getUnidadeId()) && x.isAtivo())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Categoria", categoriaId));
        c.setCategoria(nova);
        return dto(a);
    }

    /** "Ver no navegador": o e-mail com os dados do destinatario, como foi enviado. */
    @Transactional(readOnly = true)
    public VersaoWebDTO versaoWeb(String token) {
        if (TOKEN_EXEMPLO.equals(token)) {
            throw new RecursoNaoEncontradoException("E-mail", token);
        }
        Alvo a = alvo(token);
        CampanhaMailing c = a.campanha();
        String unidadeNome = nomeUnidade(c.getUnidadeId());
        Contato ct = a.contato() != null ? a.contato() : avulso(c, a.envio());
        ContextoMailing.Contexto ctx = contexto.doContato(ct, unidadeNome, token);
        return new VersaoWebDTO(MotorVariaveis.texto(c.getAssunto(), ctx.valores()),
                EditorEmailService.renderizar(c.getHtmlCompilado(), null, ctx));
    }

    private Alvo alvo(String token) {
        if (token == null || token.length() < 20 || token.length() > 64) {
            throw new RecursoNaoEncontradoException("Link", token);
        }
        CampanhaEnvio e = envios.findByTokenRastreio(token)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Link", token));
        CampanhaMailing c = campanhas.findById(e.getCampanhaId()).orElseThrow();
        Contato ct = e.getContatoId() == null ? null : contatos.findById(e.getContatoId()).orElse(null);
        return new Alvo(e, c, ct);
    }

    private DescadastroMailingDTO dto(Alvo a) {
        Long unidadeId = a.campanha().getUnidadeId();
        boolean descadastrado = (a.contato() != null && a.contato().getStatus() != StatusContato.ATIVO)
                || supressao.suprimido(unidadeId, a.envio().getEmail());
        List<DescadastroMailingDTO.Categoria> cats = List.of();
        if (a.contato() != null && !descadastrado && configuracao.limites(unidadeId).trocaCategoriaPermitida()) {
            cats = categorias.findByUnidadeIdOrderByNomeAsc(unidadeId).stream().filter(CategoriaContato::isAtivo)
                    .map(x -> new DescadastroMailingDTO.Categoria(x.getId(), x.getNome(), x.getDescricao()))
                    .toList();
        }
        return new DescadastroMailingDTO(unidadeId, nomeUnidade(unidadeId), mascarar(a.envio().getEmail()), descadastrado,
                false, a.contato() == null || a.contato().getCategoria() == null ? null
                        : a.contato().getCategoria().getId(),
                cats);
    }

    private String nomeUnidade(Long unidadeId) {
        return unidades.findById(unidadeId).map(u -> u.getNome()).orElse("");
    }

    private static Contato avulso(CampanhaMailing c, CampanhaEnvio e) {
        Contato x = new Contato();
        x.setUnidadeId(c.getUnidadeId());
        x.setEmail(e.getEmail());
        x.setEmailNormalizado(e.getEmail());
        x.setNome(e.getNome() == null ? "" : e.getNome());
        return x;
    }

    /** maria.souza@exemplo.com → m***a@exemplo.com */
    static String mascarar(String email) {
        int arroba = email == null ? -1 : email.indexOf('@');
        if (arroba <= 0) {
            return "***";
        }
        String nome = email.substring(0, arroba);
        String inicio = nome.substring(0, 1);
        String fim = nome.length() > 2 ? nome.substring(nome.length() - 1) : "";
        return inicio + "***" + fim + email.substring(arroba);
    }
}

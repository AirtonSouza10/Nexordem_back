package com.nexordem.mailing.email;

import com.nexordem.variaveis.CatalogoVariaveis;
import com.nexordem.variaveis.ContextoVariaveis;
import com.nexordem.variaveis.Formatadores;
import com.nexordem.variaveis.VariavelRegistry;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.MarcaEmail;
import com.nexordem.mailing.entidade.Contato;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Valores das variaveis do mailing para um contato (ou de exemplo, na previa sem contato). */
@Component
@RequiredArgsConstructor
public class ContextoMailing {

    public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter EXTENSO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy",
            ContextoEmail.PT_BR);

    /** Variaveis cujo valor e HTML gerado pelo sistema. */
    public static final Set<String> BRUTAS = Set.of("unidade.logo");

    public record Contexto(Map<String, String> valores, Map<String, String> brutos, String dadosDe) {
    }

    private final MarcaEmail marcas;
    private final VariavelRegistry registry;
    private final ObjectMapper json;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    public List<VariavelEmailDTO> variaveis(Long unidadeId) {
        return registry.legado(ContextoVariaveis.MAILING_CONTATO, unidadeId);
    }

    public Set<String> conhecidas(Long unidadeId) {
        return registry.conhecidas(ContextoVariaveis.MAILING_CONTATO, unidadeId);
    }

    /**
     * @param token token do destinatario para os links publicos; nulo = links de exemplo (previa e teste)
     */
    public Contexto doContato(Contato c, String unidadeNome, String token) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("contato.nome", vazio(c.getNome()));
        v.put("contato.primeiroNome", primeiroNome(c.getNome()));
        v.put("contato.email", vazio(c.getEmail()));
        v.put("contato.organizacao", vazio(c.getOrganizacao()));
        v.put("contato.cargo", vazio(c.getCargo()));
        v.put("contato.telefone", vazio(c.getTelefone()));
        v.put("contato.cidade", vazio(c.getCidade()));
        v.put("contato.uf", vazio(c.getUf()));
        Map<String, Object> extras = json.readValue(c.getCamposExtras() == null ? "{}" : c.getCamposExtras(),
                new TypeReference<Map<String, Object>>() {
                });
        extras.forEach((k, x) -> v.putIfAbsent("contato." + k, x == null ? "" : String.valueOf(x)));
        v.put("categoria.nome", c.getCategoria() == null ? "" : c.getCategoria().getNome());
        return comum(v, c.getUnidadeId(), unidadeNome, token,
                (c.getNome() == null || c.getNome().isBlank() ? c.getEmail() : c.getNome()) + " · " + c.getEmail());
    }

    public Contexto ficticio(Long unidadeId, String unidadeNome) {
        Map<String, String> v = new LinkedHashMap<>();
        CatalogoVariaveis.exemplos(ContextoVariaveis.MAILING_CONTATO).forEach((k, x) -> {
            if (!x.isEmpty()) {
                v.put(k, x);
            }
        });
        return comum(v, unidadeId, unidadeNome, null, "Dados de exemplo");
    }

    private Contexto comum(Map<String, String> v, Long unidadeId, String unidadeNome, String token, String dadosDe) {
        v.put("unidade.nome", vazio(unidadeNome));
        v.put("data.hoje", LocalDate.now(FUSO).format(EXTENSO));
        v.put("data.hoje" + Formatadores.BRUTO, LocalDate.now(FUSO).toString());
        String t = token == null ? "exemplo" : token;
        v.put("link.descadastro", frontUrl + "/m/descadastro/" + t);
        v.put("link.preferencias", frontUrl + "/m/preferencias/" + t);
        v.put("link.verNoNavegador", frontUrl + "/m/ver/" + t);
        Map<String, String> brutos = new LinkedHashMap<>();
        MarcaEmail.Marca marca = marcas.daUnidade(unidadeId, unidadeNome);
        v.put("unidade.logoUrl", marca.logoUrl());
        brutos.put("unidade.logo", marca.img());
        return new Contexto(v, brutos, dadosDe);
    }

    static String primeiroNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return "";
        }
        return nome.trim().split("\\s+")[0];
    }

    private static String vazio(String s) {
        return s == null ? "" : s;
    }
}

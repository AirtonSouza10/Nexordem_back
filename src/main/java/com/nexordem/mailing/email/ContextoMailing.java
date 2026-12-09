package com.nexordem.mailing.email;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.email.ContextoEmail;
import com.nexordem.email.MarcaEmail;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.repository.ContatoRepository;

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

    public record Variavel(String nome, String descricao, String exemplo) {
    }

    /** Variaveis padrao do editor. Os campos extras dos contatos entram como contato.&lt;chave&gt;. */
    public static final List<Variavel> PADRAO = List.of(
            new Variavel("contato.nome", "Nome completo", "Maria Aparecida Souza"),
            new Variavel("contato.primeiroNome", "Primeiro nome", "Maria"),
            new Variavel("contato.email", "E-mail", "maria@exemplo.com.br"),
            new Variavel("contato.organizacao", "Organização", "Souza & Associados"),
            new Variavel("contato.cargo", "Cargo", "Sócia"),
            new Variavel("contato.telefone", "Telefone", "(61) 99999-0000"),
            new Variavel("contato.cidade", "Cidade", "Brasília"),
            new Variavel("contato.uf", "UF", "DF"),
            new Variavel("categoria.nome", "Categoria do contato", "Previdenciário"),
            new Variavel("unidade.nome", "Nome da unidade", "Subseção de Ceilândia"),
            new Variavel("unidade.logo", "Logotipo da unidade (imagem)", ""),
            new Variavel("unidade.logoUrl", "Endereço do logotipo da unidade (para imagens)", ""),
            new Variavel("link.descadastro", "Link de descadastro (obrigatório no rodapé)", ""),
            new Variavel("link.preferencias", "Link da página de preferências", ""),
            new Variavel("link.verNoNavegador", "Link \"ver no navegador\"", ""),
            new Variavel("data.hoje", "Data de hoje por extenso", "9 de dezembro de 2026"));

    /** Variaveis cujo valor e HTML gerado pelo sistema. */
    public static final Set<String> BRUTAS = Set.of("unidade.logo");

    public record Contexto(Map<String, String> valores, Map<String, String> brutos, String dadosDe) {
    }

    private final MarcaEmail marcas;
    private final ContatoRepository contatos;
    private final ObjectMapper json;

    @Value("${api.front.url:http://localhost:4200}")
    private String frontUrl;

    public List<VariavelEmailDTO> variaveis(Long unidadeId) {
        List<VariavelEmailDTO> lista = new ArrayList<>(
                PADRAO.stream().map(v -> new VariavelEmailDTO(v.nome(), v.descricao(), v.exemplo())).toList());
        for (String k : contatos.chavesExtras(unidadeId)) {
            if (k.matches("[A-Za-z][\\w]*")) {
                lista.add(new VariavelEmailDTO("contato." + k, "Campo extra: " + k, ""));
            }
        }
        return lista;
    }

    public Set<String> conhecidas(Long unidadeId) {
        Set<String> s = new LinkedHashSet<>();
        variaveis(unidadeId).forEach(v -> s.add(v.nome()));
        return s;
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
        for (Variavel x : PADRAO) {
            if (!x.exemplo().isEmpty()) {
                v.put(x.nome(), x.exemplo());
            }
        }
        return comum(v, unidadeId, unidadeNome, null, "Dados de exemplo");
    }

    private Contexto comum(Map<String, String> v, Long unidadeId, String unidadeNome, String token, String dadosDe) {
        v.put("unidade.nome", vazio(unidadeNome));
        v.put("data.hoje", LocalDate.now(FUSO).format(EXTENSO));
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

package com.nexordem.variaveis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.nexordem.dto.VariavelEmailDTO;
import com.nexordem.exceptions.NegocioException;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.variaveis.dto.VariaveisContextoDTO;
import com.nexordem.variaveis.dto.VariavelDTO;

import lombok.RequiredArgsConstructor;

/**
 * Registro central das variaveis: o que existe em cada contexto (do {@link CatalogoVariaveis}, mais os campos
 * extras dos contatos do mailing), as formatacoes sugeridas e a validacao que impede salvar um texto com variavel
 * desconhecida ou formatacao errada.
 */
@Component
@RequiredArgsConstructor
public class VariavelRegistry {

    /** Chave aceita para um campo extra de contato. */
    private static final Pattern CHAVE_EXTRA = Pattern.compile("[A-Za-z]\\w*");

    private final ContatoRepository contatos;

    /** Variaveis do contexto. unidadeId: no mailing, inclui os campos extras dos contatos da unidade. */
    public List<DefinicaoVariavel> definicoes(ContextoVariaveis contexto, Long unidadeId) {
        List<DefinicaoVariavel> r = new ArrayList<>(CatalogoVariaveis.de(contexto));
        if (contexto == ContextoVariaveis.MAILING_CONTATO && unidadeId != null) {
            for (String k : contatos.chavesExtras(unidadeId)) {
                String chave = "contato." + k;
                if (CHAVE_EXTRA.matcher(k).matches() && r.stream().noneMatch(d -> d.chave().equals(chave))) {
                    r.add(new DefinicaoVariavel(chave, "Campo extra: " + k, "Campo extra do contato: " + k,
                            TipoVariavel.TEXTO, GrupoVariavel.CONTATO, "", null, false));
                }
            }
        }
        return r;
    }

    /** Nomes aceitos no contexto (os do menu e os tolerados). */
    public Set<String> conhecidas(ContextoVariaveis contexto, Long unidadeId) {
        Set<String> s = new LinkedHashSet<>();
        definicoes(contexto, unidadeId).forEach(d -> s.add(d.chave()));
        s.addAll(CatalogoVariaveis.toleradas(contexto));
        return s;
    }

    /** Formato antigo dos endpoints de variaveis (nome, descricao, exemplo). */
    public List<VariavelEmailDTO> legado(ContextoVariaveis contexto, Long unidadeId) {
        return definicoes(contexto, unidadeId).stream()
                .map(d -> new VariavelEmailDTO(d.chave(), d.descricao(), d.exemplo())).toList();
    }

    public VariaveisContextoDTO menu(ContextoVariaveis contexto, Long unidadeId) {
        Map<GrupoVariavel, List<VariavelDTO>> grupos = new LinkedHashMap<>();
        for (GrupoVariavel g : GrupoVariavel.values()) {
            grupos.put(g, new ArrayList<>());
        }
        Map<String, String> exemplos = CatalogoVariaveis.exemplos(contexto);
        for (DefinicaoVariavel d : definicoes(contexto, unidadeId)) {
            grupos.get(d.grupo()).add(new VariavelDTO(d.chave(), d.rotulo(), d.descricao(), d.tipo(), d.grupo(),
                    d.exemplo(), d.bruta(), d.bruta() ? List.of() : formatacoes(d, exemplos)));
        }
        List<VariaveisContextoDTO.Grupo> lista = grupos.entrySet().stream().filter(e -> !e.getValue().isEmpty())
                .map(e -> new VariaveisContextoDTO.Grupo(e.getKey(), e.getKey().rotulo(), List.copyOf(e.getValue())))
                .toList();
        return new VariaveisContextoDTO(contexto, lista, List.copyOf(CatalogoVariaveis.toleradas(contexto)),
                Formatadores.NOMES.stream().sorted().toList());
    }

    /**
     * Problemas das variaveis nos textos (desconhecidas e formatacoes erradas), uma linha por problema; vazio =
     * tudo certo. Variaveis dentro de secoes Mustache ({{#x}}) tambem sao conferidas.
     */
    public List<String> problemas(ContextoVariaveis contexto, Long unidadeId, String... textos) {
        Set<String> conhecidas = conhecidas(contexto, unidadeId);
        Map<String, TipoVariavel> tipos = new LinkedHashMap<>();
        definicoes(contexto, unidadeId).forEach(d -> tipos.put(d.chave(), d.tipo()));
        boolean extrasLivres = contexto == ContextoVariaveis.MAILING_CONTATO && unidadeId == null;
        Set<String> desconhecidas = new LinkedHashSet<>();
        Set<String> formatacoes = new LinkedHashSet<>();
        for (String texto : textos) {
            if (texto == null || texto.isEmpty()) {
                continue;
            }
            for (MotorVariaveis.Expressao e : MotorVariaveis.expressoes(texto)) {
                if (!conhecidas.contains(e.nome()) && !(extrasLivres && extraDeContato(e.nome()))) {
                    desconhecidas.add("{{" + e.nome() + "}}");
                }
                for (Formatadores.Filtro f : e.filtros()) {
                    String p = Formatadores.problema(f);
                    if (p == null && !f.padrao() && Formatadores.SO_DATA.contains(f.nome())
                            && tipos.containsKey(e.nome()) && tipos.get(e.nome()) != TipoVariavel.DATA) {
                        p = "a formatação \"" + f.nome() + "\" só vale para datas";
                    }
                    if (p != null) {
                        formatacoes.add(e.original() + ": " + p);
                    }
                }
            }
            for (String secao : Condicoes.nomes(texto)) {
                if (!conhecidas.contains(secao)) {
                    desconhecidas.add("{{#" + secao + "}}");
                }
            }
        }
        List<String> r = new ArrayList<>();
        if (!desconhecidas.isEmpty()) {
            r.add((desconhecidas.size() == 1 ? "Variável desconhecida: " : "Variáveis desconhecidas: ")
                    + String.join(", ", desconhecidas));
        }
        r.addAll(formatacoes);
        return r;
    }

    /** Recusa o salvamento se houver variavel desconhecida ou formatacao errada. */
    public void validar(ContextoVariaveis contexto, Long unidadeId, String... textos) {
        List<String> p = problemas(contexto, unidadeId, textos);
        if (!p.isEmpty()) {
            throw new NegocioException("VARIAVEL_INVALIDA", String.join(". ", p) + ". Corrija antes de salvar.");
        }
    }

    private static boolean extraDeContato(String nome) {
        return nome.startsWith("contato.") && CHAVE_EXTRA.matcher(nome.substring(8)).matches();
    }

    private static List<VariavelDTO.FormatacaoDTO> formatacoes(DefinicaoVariavel d, Map<String, String> exemplos) {
        List<String[]> sugestoes = switch (d.tipo()) {
            case DATA -> List.<String[]>of(new String[] { "data:\"dd/MM/yyyy\"", "Data curta" },
                    new String[] { "data:\"d 'de' MMMM 'de' yyyy\"", "Data por extenso" },
                    new String[] { "data:\"EEEE, d 'de' MMMM\"", "Dia da semana e data" },
                    new String[] { "data:\"MMMM 'de' yyyy\"", "Mês e ano" },
                    new String[] { "extenso", "Data em ata (Aos dez dias do mês de...)" },
                    new String[] { "horas", "Só a hora" });
            case NUMERO -> List.<String[]>of(new String[] { "horas", "Horas abreviadas" });
            case TEXTO -> List.<String[]>of(new String[] { "maiusculas", "Maiúsculas" },
                    new String[] { "minusculas", "Minúsculas" }, new String[] { "capitalizar", "Iniciais maiúsculas" });
            default -> List.<String[]>of();
        };
        if (d.tipo() == TipoVariavel.DATA && (d.exemploBruto() == null || !d.exemploBruto().contains("T"))) {
            // so data, sem hora: "horas" nao se aplica
            sugestoes = sugestoes.stream().filter(s -> !s[0].equals("horas")).toList();
        }
        Map<String, String> valores = new LinkedHashMap<>(exemplos);
        valores.putIfAbsent(d.chave(), d.exemplo());
        if (d.exemploBruto() != null) {
            valores.putIfAbsent(d.chave() + Formatadores.BRUTO, d.exemploBruto());
        }
        return sugestoes.stream().map(s -> new VariavelDTO.FormatacaoDTO(s[0], s[1],
                MotorVariaveis.valor(d.chave(), "| " + s[0], valores))).toList();
    }
}

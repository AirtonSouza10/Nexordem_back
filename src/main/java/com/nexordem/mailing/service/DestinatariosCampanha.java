package com.nexordem.mailing.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.nexordem.exceptions.NegocioException;
import com.nexordem.mailing.dto.ContagemDestinatariosDTO;
import com.nexordem.mailing.dto.DestinatariosRequestDTO;
import com.nexordem.mailing.entidade.CategoriaContato;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.enumerator.StatusContato;
import com.nexordem.mailing.enumerator.TipoDestinatario;
import com.nexordem.mailing.repository.CategoriaContatoRepository;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.mailing.repository.SupressaoEmailRepository;

import lombok.RequiredArgsConstructor;

/**
 * Monta a lista de destinatarios de uma campanha: junta categorias, contatos escolhidos ou o envio individual e
 * marca quem fica de fora (descadastrado, bounce, invalido, supressao, e-mail repetido).
 */
@Component
@RequiredArgsConstructor
public class DestinatariosCampanha {

    public static final int MAX_CONTATOS_ESCOLHIDOS = 5000;

    /** Por que o destinatario fica de fora; nulo = recebe. */
    public enum Motivo {
        DESCADASTRADO, BOUNCE, INVALIDO, SUPRESSAO, DUPLICADO
    }

    /** Um destinatario: contato (ou nulo no e-mail avulso), e-mail normalizado, nome e motivo de ficar de fora. */
    public record Alvo(Contato contato, String email, String nome, Motivo motivo) {

        public boolean recebe() {
            return motivo == null;
        }
    }

    private final ContatoRepository contatos;
    private final CategoriaContatoRepository categorias;
    private final SupressaoEmailRepository supressao;

    public List<Alvo> resolver(DestinatariosRequestDTO d) {
        Long unidadeId = d.unidadeId();
        List<Contato> lista = new ArrayList<>();
        String avulso = null;
        String nomeAvulso = null;
        TipoDestinatario tipo = d.tipoDestinatario() == null ? TipoDestinatario.CATEGORIAS : d.tipoDestinatario();
        switch (tipo) {
            case CATEGORIAS -> {
                Set<Long> ids = semNulos(d.categoriaIds());
                if (!ids.isEmpty()) {
                    for (CategoriaContato c : categorias.findAllById(ids)) {
                        if (!c.getUnidadeId().equals(unidadeId)) {
                            throw new NegocioException("CATEGORIA_INVALIDA", "Categoria de outra unidade.");
                        }
                    }
                    lista.addAll(contatos.dasCategorias(unidadeId, ids));
                }
            }
            case CONTATOS -> {
                Set<Long> ids = semNulos(d.contatoIds());
                if (ids.size() > MAX_CONTATOS_ESCOLHIDOS) {
                    throw new NegocioException("CONTATOS_LIMITE", "Escolha no máximo " + MAX_CONTATOS_ESCOLHIDOS
                            + " contatos; para mais, use categorias.");
                }
                if (!ids.isEmpty()) {
                    lista.addAll(contatos.escolhidos(unidadeId, ids));
                }
            }
            case INDIVIDUAL -> {
                Set<Long> ids = semNulos(d.contatoIds());
                if (!ids.isEmpty()) {
                    lista.addAll(contatos.escolhidos(unidadeId, List.of(ids.iterator().next())));
                } else if (d.emailAvulso() != null && !d.emailAvulso().isBlank()) {
                    String e = EmailsMailing.normalizar(d.emailAvulso());
                    // se o e-mail ja e de um contato, valem o status e os dados dele
                    var existente = contatos.findByUnidadeIdAndEmailNormalizado(unidadeId, e);
                    if (existente.isPresent()) {
                        lista.add(existente.get());
                    } else {
                        avulso = e;
                        nomeAvulso = d.nomeAvulso() == null || d.nomeAvulso().isBlank() ? null : d.nomeAvulso().trim();
                    }
                }
            }
        }
        Set<String> emails = new HashSet<>();
        lista.forEach(c -> emails.add(c.getEmailNormalizado()));
        if (avulso != null) {
            emails.add(avulso);
        }
        Set<String> suprimidos = emails.isEmpty() ? Set.of() : new HashSet<>(supressao.suprimidos(unidadeId, emails));
        List<Alvo> alvos = classificar(lista, suprimidos);
        if (avulso != null) {
            Motivo m = !EmailsMailing.valido(avulso) ? Motivo.INVALIDO
                    : suprimidos.contains(avulso) ? Motivo.SUPRESSAO : null;
            alvos.add(new Alvo(null, avulso, nomeAvulso, m));
        }
        return alvos;
    }

    /** Regras de quem fica de fora, na ordem: status do contato, e-mail invalido, supressao, repetido. */
    static List<Alvo> classificar(List<Contato> lista, Set<String> suprimidos) {
        List<Alvo> alvos = new ArrayList<>(lista.size());
        Set<String> vistos = new HashSet<>();
        for (Contato c : lista) {
            String email = EmailsMailing.normalizar(c.getEmailNormalizado() == null ? c.getEmail()
                    : c.getEmailNormalizado());
            Motivo m;
            if (c.getStatus() == StatusContato.DESCADASTRADO) {
                m = Motivo.DESCADASTRADO;
            } else if (c.getStatus() == StatusContato.BOUNCE) {
                m = Motivo.BOUNCE;
            } else if (c.getStatus() == StatusContato.INVALIDO || !EmailsMailing.valido(email)) {
                m = Motivo.INVALIDO;
            } else if (suprimidos.contains(email)) {
                m = Motivo.SUPRESSAO;
            } else if (!vistos.add(email)) {
                m = Motivo.DUPLICADO;
            } else {
                m = null;
            }
            alvos.add(new Alvo(c, email, c.getNome(), m));
        }
        return alvos;
    }

    public static ContagemDestinatariosDTO contar(List<Alvo> alvos) {
        int[] n = new int[Motivo.values().length];
        int total = 0;
        Map<Long, ContagemDestinatariosDTO.PorCategoria> porCategoria = new LinkedHashMap<>();
        for (Alvo a : alvos) {
            if (a.motivo() != null) {
                n[a.motivo().ordinal()]++;
                continue;
            }
            total++;
            if (a.contato() != null && a.contato().getCategoria() != null) {
                CategoriaContato c = a.contato().getCategoria();
                porCategoria.merge(c.getId(), new ContagemDestinatariosDTO.PorCategoria(c.getId(), c.getNome(),
                        c.getCor(), 1), (x, y) -> new ContagemDestinatariosDTO.PorCategoria(x.categoriaId(), x.nome(),
                                x.cor(), x.total() + 1));
            }
        }
        return new ContagemDestinatariosDTO(total, alvos.size(), n[Motivo.DESCADASTRADO.ordinal()],
                n[Motivo.BOUNCE.ordinal()], n[Motivo.INVALIDO.ordinal()], n[Motivo.SUPRESSAO.ordinal()],
                n[Motivo.DUPLICADO.ordinal()], List.copyOf(porCategoria.values()));
    }

    private static Set<Long> semNulos(Collection<Long> ids) {
        Set<Long> s = new java.util.LinkedHashSet<>();
        if (ids != null) {
            ids.stream().filter(java.util.Objects::nonNull).forEach(s::add);
        }
        return s;
    }
}

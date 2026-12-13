package com.nexordem.mailing.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nexordem.enumerator.AcaoAuditoria;
import com.nexordem.mailing.dto.ImportarPessoasDTO;
import com.nexordem.mailing.dto.OpcoesImportarPessoasDTO;
import com.nexordem.mailing.dto.ResultadoImportacaoPessoasDTO;
import com.nexordem.mailing.entidade.CategoriaContato;
import com.nexordem.mailing.entidade.Contato;
import com.nexordem.mailing.enumerator.AcaoDuplicado;
import com.nexordem.mailing.enumerator.BaseLegalLgpd;
import com.nexordem.mailing.enumerator.OrigemContato;
import com.nexordem.mailing.repository.ContatoRepository;
import com.nexordem.service.AuditoriaService;

import lombok.RequiredArgsConstructor;

/**
 * Traz Pessoas ja cadastradas como contatos de uma categoria (mantendo pessoa_id): integrantes aprovados de
 * comissoes da unidade e/ou inscritos (nao cancelados) em eventos da unidade, com filtro opcional por tipo.
 */
@Service
@RequiredArgsConstructor
public class ImportacaoPessoasService {

    private static final String LIGADA_A_UNIDADE = """
            (exists (select 1 from vinculo_comissao v join comissao c on c.id = v.comissao_id
                     where v.pessoa_id = p.id and v.status = 'APROVADO' and c.unidade_id = :unidade
                     and (:todasComissoes or c.id in (:comissoes)))
             or exists (select 1 from inscricao_evento i join evento e on e.id = i.evento_id
                     where i.pessoa_id = p.id and i.status not in ('CANCELADA', 'RECUSADA') and e.unidade_id = :unidade
                     and (:todosEventos or e.id in (:eventos))))""";

    private final NamedParameterJdbcTemplate jdbc;
    private final ContatoRepository contatos;
    private final CategoriaContatoService categorias;
    private final ContatoService contatoService;
    private final SupressaoService supressao;
    private final MailingAcessoService acesso;
    private final AuditoriaService auditoria;

    record PessoaEncontrada(Long id, String nome, String email, String telefone) {
    }

    @Transactional(readOnly = true)
    public OpcoesImportarPessoasDTO opcoes(Long unidadeId) {
        acesso.exigir(unidadeId);
        var p = new MapSqlParameterSource("unidade", unidadeId);
        var comissoes = jdbc.query("""
                select c.id, c.nome, (select count(*) from vinculo_comissao v where v.comissao_id = c.id
                                      and v.status = 'APROVADO') as pessoas
                from comissao c where c.unidade_id = :unidade and c.ativo order by c.nome""", p,
                (rs, i) -> new OpcoesImportarPessoasDTO.Opcao(rs.getLong(1), rs.getString(2), rs.getLong(3)));
        var eventos = jdbc.query("""
                select e.id, e.titulo, e.data_inicio, (select count(*) from inscricao_evento i where i.evento_id = e.id
                                      and i.status not in ('CANCELADA', 'RECUSADA')) as inscritos
                from evento e where e.unidade_id = :unidade order by e.data_inicio desc limit 200""", p,
                (rs, i) -> new OpcoesImportarPessoasDTO.Evento(rs.getLong(1), rs.getString(2),
                        rs.getTimestamp(3).toLocalDateTime(), rs.getLong(4)));
        var tipos = jdbc.query("select codigo, nome from tipo_pessoa where ativo and empresa_id = (select u.empresa_id from unidade u where u.id = :unidade) order by ordem, nome", p,
                (rs, i) -> new OpcoesImportarPessoasDTO.Tipo(rs.getString(1), rs.getString(2)));
        return new OpcoesImportarPessoasDTO(comissoes, eventos, tipos);
    }

    @Transactional(readOnly = true)
    public ResultadoImportacaoPessoasDTO previa(ImportarPessoasDTO dto) {
        return executar(dto, false);
    }

    @Transactional
    public ResultadoImportacaoPessoasDTO importar(ImportarPessoasDTO dto) {
        return executar(dto, true);
    }

    private ResultadoImportacaoPessoasDTO executar(ImportarPessoasDTO dto, boolean gravar) {
        acesso.exigir(dto.unidadeId());
        CategoriaContato categoria = categorias.destinoDaUnidade(dto.categoriaId(), dto.unidadeId());
        ContatoService.exigirConsentimento(dto.baseLegalLgpd(), true);
        List<PessoaEncontrada> pessoas = buscar(dto);
        int semEmail = 0, invalido = 0, suprimidas = 0, novos = 0, atualizados = 0, ignorados = 0;
        Map<String, PessoaEncontrada> porEmail = new HashMap<>();
        for (PessoaEncontrada p : pessoas) {
            String e = EmailsMailing.normalizar(p.email());
            if (e.isEmpty()) {
                semEmail++;
            } else if (!EmailsMailing.valido(e)) {
                invalido++;
            } else if (porEmail.putIfAbsent(e, p) != null) {
                ignorados++; // duas pessoas com o mesmo e-mail: um contato so
            }
        }
        Map<String, Contato> existentes = new HashMap<>();
        List<String> emails = new ArrayList<>(porEmail.keySet());
        for (int i = 0; i < emails.size(); i += 1000) {
            for (Contato c : contatos.findByUnidadeIdAndEmailNormalizadoIn(dto.unidadeId(),
                    emails.subList(i, Math.min(i + 1000, emails.size())))) {
                existentes.put(c.getEmailNormalizado(), c);
            }
        }
        Set<String> bloqueados = supressao.suprimidos(dto.unidadeId(), porEmail.keySet());
        List<Contato> salvar = new ArrayList<>();
        LocalDateTime agora = LocalDateTime.now();
        for (var e : porEmail.entrySet()) {
            PessoaEncontrada p = e.getValue();
            Contato c = existentes.get(e.getKey());
            if (c != null) {
                if (dto.acaoDuplicado() == AcaoDuplicado.IGNORAR) {
                    ignorados++;
                    continue;
                }
                atualizados++;
                if (gravar) {
                    contatoService.preencher(c, categoria, p.nome(), c.getEmail(),
                            p.telefone() == null ? c.getTelefone() : p.telefone(), c.getOrganizacao(), c.getCargo(),
                            c.getCidade(), c.getUf(), p.id(), null);
                    salvar.add(c);
                }
                continue;
            }
            if (bloqueados.contains(e.getKey())) {
                suprimidas++;
                continue;
            }
            novos++;
            if (gravar) {
                c = new Contato();
                c.setUnidadeId(dto.unidadeId());
                c.setOrigem(OrigemContato.PESSOAS);
                c.setBaseLegalLgpd(dto.baseLegalLgpd());
                c.setCriadoPor(acesso.usuarioId());
                if (dto.baseLegalLgpd() == BaseLegalLgpd.CONSENTIMENTO) {
                    c.setConsentimentoEm(agora);
                }
                contatoService.preencher(c, categoria, p.nome(), p.email(), p.telefone(), null, null, null, null,
                        p.id(), null);
                salvar.add(c);
            }
        }
        if (gravar) {
            contatos.saveAll(salvar);
            contatos.flush();
            auditoria.registrar(ContatoService.ENTIDADE, null, AcaoAuditoria.CRIACAO, null,
                    Map.of("importacaoPessoas", dto, "novos", novos, "atualizados", atualizados));
        }
        return new ResultadoImportacaoPessoasDTO(pessoas.size(), semEmail, invalido, suprimidas, novos, atualizados,
                ignorados);
    }

    private List<PessoaEncontrada> buscar(ImportarPessoasDTO dto) {
        boolean temComissoes = dto.comissaoIds() != null && !dto.comissaoIds().isEmpty();
        boolean temEventos = dto.eventoIds() != null && !dto.eventoIds().isEmpty();
        boolean temTipos = dto.tipos() != null && !dto.tipos().isEmpty();
        StringBuilder sql = new StringBuilder("""
                select p.id, p.nome_completo, p.email, p.telefone from pessoa p where p.ativo""");
        var params = new MapSqlParameterSource("unidade", dto.unidadeId());
        params.addValue("comissoes", temComissoes ? new HashSet<>(dto.comissaoIds()) : List.of(-1L));
        params.addValue("eventos", temEventos ? new HashSet<>(dto.eventoIds()) : List.of(-1L));
        if (temComissoes || temEventos) {
            // so as comissoes/eventos escolhidos (a uniao dos dois)
            List<String> partes = new ArrayList<>();
            if (temComissoes) {
                partes.add("""
                        exists (select 1 from vinculo_comissao v join comissao c on c.id = v.comissao_id
                        where v.pessoa_id = p.id and v.status = 'APROVADO' and c.unidade_id = :unidade
                        and c.id in (:comissoes))""");
            }
            if (temEventos) {
                partes.add("""
                        exists (select 1 from inscricao_evento i join evento e on e.id = i.evento_id
                        where i.pessoa_id = p.id and i.status not in ('CANCELADA', 'RECUSADA')
                        and e.unidade_id = :unidade and e.id in (:eventos))""");
            }
            sql.append(" and (").append(String.join(" or ", partes)).append(")");
        } else if (temTipos) {
            params.addValue("todasComissoes", true);
            params.addValue("todosEventos", true);
            sql.append(" and ").append(LIGADA_A_UNIDADE);
        } else {
            throw new com.nexordem.exceptions.NegocioException("FILTRO_OBRIGATORIO",
                    "Escolha ao menos uma comissão, um evento ou um tipo de pessoa.");
        }
        if (temTipos) {
            params.addValue("tipos", new HashSet<>(dto.tipos()));
            sql.append(" and p.tipo in (:tipos)");
        }
        sql.append(" order by p.nome_completo");
        return jdbc.query(sql.toString(), params,
                (rs, i) -> new PessoaEncontrada(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)));
    }
}

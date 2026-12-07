"""
Importa as planilhas de comissoes de Ceilandia para o banco do Nexordem.

Uso:
    python -I scripts/importar_ceilandia.py <COMISSOES_CONSOLIDADAS.xlsx> <inscricoes_all.xlsx> <saida.sql>

Gera um script SQL (transacao unica) que deve ser aplicado com psql. O SQL e idempotente:
- comissoes sao localizadas pelo nome normalizado na subsecao Ceilandia;
- pessoas sao localizadas por OAB, depois CPF, depois nome (apenas cadastros sem documento);
- vinculos ja existentes (mesma pessoa e comissao) nao sao recriados;
- cargo de diretoria ja ocupado vira MEMBRO, com observacao.

Nenhum dado pessoal e impresso: o resumo mostra apenas contagens.
O arquivo SQL gerado contem dados pessoais: nao versionar e apagar apos o uso.
"""
import difflib
import re
import sys
import unicodedata
from collections import Counter, OrderedDict

import openpyxl

UNIDADE = "Ceilândia"

CARGOS = {
    "presidente": "PRESIDENTE",
    "vice-presidente": "VICE_PRESIDENTE",
    "secretario(a)-geral": "SECRETARIO_GERAL",
    "secretario(a) adjunto(a)": "SECRETARIO_ADJUNTO",
    "membro": "MEMBRO",
}
DIRETORIA = ["PRESIDENTE", "VICE_PRESIDENTE", "SECRETARIO_GERAL", "SECRETARIO_ADJUNTO"]
NOME_CARGO = {"PRESIDENTE": "Presidente", "VICE_PRESIDENTE": "Vice-Presidente",
              "SECRETARIO_GERAL": "Secretário(a)-Geral", "SECRETARIO_ADJUNTO": "Secretário(a) Adjunto(a)"}
CONTATO = {"ok": "OK", "sem marcacao": "SEM_MARCACAO", "nao consta nas fichas": "NAO_CONSTA_FICHAS",
           "manuscrito": "SEM_MARCACAO"}
PRIORIDADE_CONTATO = {"OK": 0, "SEM_MARCACAO": 1, "SEM_CONTATO": 2, "NAO_CONSTA_FICHAS": 3}
STATUS_DIRETORIA = {"ok": "OK", "falta integrantes": "FALTA_INTEGRANTES", "sem contato": "SEM_CONTATO"}

# nomes usados no formulario de inscricao -> nome da comissao na planilha consolidada
ALIAS = {
    "saude": "Direito da Saúde",
    "previdenciario": "Direito Previdenciário",
    "trabalho": "Direito do Trabalho",
    "empresarial": "Direito Empresarial",
    "direito de animais": "Direito e Proteção dos Animais",
    "enfrentamento a violencia intrafamiliar e da mulher": "Violência Intrafamiliar e Doméstica",
    "diversidade sexual": "Diversidade Sexual",  # nao existe na consolidada: sera criada
}
MINUSCULAS = {"de", "da", "do", "das", "dos", "e"}


def norm(s):
    s = unicodedata.normalize("NFKD", str(s or "")).encode("ascii", "ignore").decode()
    return re.sub(r"\s+", " ", s).strip().lower()


def digitos(s):
    return re.sub(r"\D", "", str(s or ""))


def cpf_valido(c):
    if len(c) != 11 or c == c[0] * 11:
        return False
    for n in (9, 10):
        soma = sum(int(c[i]) * (n + 1 - i) for i in range(n))
        if (soma * 10 % 11) % 10 != int(c[n]):
            return False
    return True


def nome_bonito(s):
    s = re.sub(r"\s+", " ", str(s or "")).strip()
    if s and (s.isupper() or s.islower()):
        partes = [p.lower() if p.lower() in MINUSCULAS and i > 0 else p.capitalize()
                  for i, p in enumerate(s.lower().split(" "))]
        s = " ".join(partes)
    return s


def linhas(arquivo, aba, linha_cabecalho):
    ws = openpyxl.load_workbook(arquivo, read_only=True, data_only=True)[aba]
    todas = list(ws.iter_rows(values_only=True))
    cab = todas[linha_cabecalho]
    return [dict(zip(cab, r)) for r in todas[linha_cabecalho + 1:] if any(r)]


def q(v):
    if v is None:
        return "NULL"
    if isinstance(v, bool):
        return "TRUE" if v else "FALSE"
    return "'" + str(v).replace("'", "''") + "'"


class Base:
    def __init__(self):
        self.comissoes = OrderedDict()  # nome_normalizado -> {nome, status}
        self.pessoas = []  # dicts
        self.vinculos = OrderedDict()  # (idx_pessoa, nome_norm_comissao) -> dict
        self.avisos = Counter()
        self.conflitos = []

    # ---------------- comissoes ----------------
    def comissao(self, nome):
        chave = norm(nome)
        if chave not in self.comissoes:
            self.comissoes[chave] = {"nome": nome, "status": None}
        return chave

    def comissao_inscricao(self, texto):
        chave = norm(texto)
        chave = re.sub(r"^comissao (de |da |do |dos |das )?", "", chave).strip()
        if chave in ALIAS:
            return self.comissao(ALIAS[chave])
        for k, c in self.comissoes.items():
            if k == chave:
                return k
        self.avisos["comissao_nova_pelo_formulario"] += 1
        return self.comissao(nome_bonito(chave))

    # ---------------- pessoas ----------------
    def pessoa(self, nome, tipo, oab=None, cpf=None, email=None, telefone=None, licenciado=False):
        nome = nome_bonito(nome)
        oab = digitos(oab) or None
        cpf = digitos(cpf) or None
        if cpf and not cpf_valido(cpf):
            self.avisos["cpf_invalido_descartado"] += 1
            cpf = None
        email = (str(email).strip().lower() or None) if email else None
        tel = digitos(telefone) or None
        if tel and len(tel) > 11:
            tel = tel[-11:]

        p = None
        if oab:
            p = next((x for x in self.pessoas if x["oab"] == oab), None)
        if p is None and cpf:
            p = next((x for x in self.pessoas if x["cpf"] == cpf), None)
        if p is None:
            # sem documento coincidente: mesmo nome (ou quase igual) e sem documento conflitante
            candidatos = [x for x in self.pessoas
                          if not (oab and x["oab"] and x["oab"] != oab)
                          and not (cpf and x["cpf"] and x["cpf"] != cpf)]
            p = next((x for x in candidatos if norm(x["nome"]) == norm(nome)), None)
            if p is None and not oab and not cpf:
                p = next((x for x in candidatos if x["tipo"] == tipo and
                          difflib.SequenceMatcher(None, norm(x["nome"]), norm(nome)).ratio() >= 0.95), None)
                if p is not None:
                    self.avisos["unificado_por_nome_parecido"] += 1

        if p is None:
            p = {"idx": len(self.pessoas), "nome": nome, "tipo": tipo, "oab": oab, "cpf": cpf,
                 "email": email, "tel": tel, "licenciado": licenciado}
            self.pessoas.append(p)
            return p

        if p["nome"] and nome and norm(p["nome"]) != norm(nome):
            self.avisos["mesmo_documento_nome_diferente"] += 1
            if len(nome) > len(p["nome"]) and not p["nome"].isupper():
                pass  # mantem o nome da primeira fonte (planilha consolidada)
        for campo, valor in (("oab", oab), ("cpf", cpf), ("email", email), ("tel", tel)):
            if valor and not p[campo]:
                p[campo] = valor
        p["licenciado"] = p["licenciado"] or licenciado
        return p

    # ---------------- vinculos ----------------
    def vinculo(self, p, comissao, cargo, status, contato, data=None, obs=None):
        chave = (p["idx"], comissao)
        atual = self.vinculos.get(chave)
        novo = {"p": p, "comissao": comissao, "cargo": cargo, "status": status, "contato": contato,
                "data": data, "obs": obs}
        if atual is None:
            self.vinculos[chave] = novo
            return
        self.avisos["vinculo_repetido_unificado"] += 1
        # mantem o mais "forte": aprovado > pendente; diretoria > membro
        if atual["status"] != "APROVADO" and status == "APROVADO":
            self.vinculos[chave] = novo
        elif atual["cargo"] not in DIRETORIA and cargo in DIRETORIA and status == atual["status"]:
            novo["data"] = novo["data"] or atual["data"]
            self.vinculos[chave] = novo
        elif data and not atual["data"]:
            atual["data"] = data

    def resolver_diretoria(self):
        por_cargo = {}
        for v in self.vinculos.values():
            if v["status"] == "APROVADO" and v["cargo"] in DIRETORIA:
                por_cargo.setdefault((v["comissao"], v["cargo"]), []).append(v)
        for (comissao, cargo), lista in por_cargo.items():
            if len(lista) < 2:
                continue
            lista.sort(key=lambda v: PRIORIDADE_CONTATO.get(v["contato"], 9))  # estavel: empate fica o 1o
            vencedor = lista[0]
            for v in lista[1:]:
                v["cargo"] = "MEMBRO"
                aviso = (f"Na planilha também consta como {NOME_CARGO[cargo]}, cargo que ficou com "
                         f"{vencedor['p']['nome']}. Conferir.")
                v["obs"] = f"{v['obs']} | {aviso}" if v["obs"] else aviso
            self.conflitos.append((self.comissoes[comissao]["nome"], NOME_CARGO[cargo], len(lista)))


def carregar(consolidada, inscricoes):
    b = Base()

    for r in linhas(consolidada, "Resumo_Comissoes", 3):
        nome = r["Comissão"]
        if not nome or str(nome).upper().startswith("TOTAL"):
            continue
        b.comissoes[b.comissao(nome)]["status"] = STATUS_DIRETORIA.get(norm(r["Status Diretoria"]))

    for r in linhas(consolidada, "Diretoria_e_Advogados", 3):
        nome = (r["Nome Completo"] or "").strip()
        if not nome or norm(nome) in ("(vago)", "vago"):
            continue
        c = b.comissao(r["Comissão"])
        cargo = CARGOS[norm(r["Cargo"])]
        p = b.pessoa(nome, "ADVOGADO", r["OAB"], r["CPF"], r["E-mail"], r["Telefone"])
        contato = CONTATO.get(norm(r["Status Contato (Ficha)"]), "SEM_MARCACAO")
        if norm(r["Status Comissão"]) == "sem contato individual":
            contato = "SEM_CONTATO"
        obs = " | ".join(x for x in (r["Observações / Pendências"], f"Fonte: {r['Origem do Dado']}") if x)
        b.vinculo(p, c, cargo, "APROVADO", contato, obs=obs)

    for r in linhas(consolidada, "Estudantes_e_Ouvintes", 3):
        nome = (r["Nome Completo"] or "").strip()
        if not nome:
            continue
        c = b.comissao(r["Comissão"])
        tipo_vinculo = norm(r["Tipo de Vínculo"])
        licenciado = "licenciado" in tipo_vinculo or "(licenciado)" in nome.lower()
        nome = re.sub(r"\s*\(licenciad[oa]\)\s*", " ", nome, flags=re.I).strip()
        oab = None
        m = re.search(r"OAB\s*(\d+)", str(r["Observações"] or ""))
        if licenciado and m:
            oab = m.group(1)
        if tipo_vinculo.startswith("estudante"):
            tipo, cargo = "ESTUDANTE", "ESTUDANTE"
        else:
            tipo, cargo = "MEMBRO_OUVINTE", "OUVINTE"
        p = b.pessoa(nome, tipo, oab, r["CPF"], r["E-mail"], r["Telefone"], licenciado)
        contato = CONTATO.get(norm(r["Status Contato (Ficha)"]), "SEM_MARCACAO")
        obs = " | ".join(x for x in (r["Observações"], f"Fonte: {r['Origem do Dado']}") if x)
        b.vinculo(p, c, cargo, "APROVADO", contato, obs=obs)

    for r in linhas(inscricoes, "Inscrições", 0):
        if norm(r.get("Sub-região")) not in ("ceilandia", ""):
            continue
        tipo = "ADVOGADO" if norm(r["Tipo"]) == "advogado" else "ESTUDANTE"
        oab = r["OAB"] if tipo == "ADVOGADO" else None
        p = b.pessoa(r["Nome"], tipo, oab, r["CPF"], r["Email"], r["Telefone"])
        status = "APROVADO" if norm(r["Status"]) == "aprovado" else "PENDENTE"
        cargo = {"ADVOGADO": "MEMBRO", "ESTUDANTE": "ESTUDANTE", "MEMBRO_OUVINTE": "OUVINTE"}[p["tipo"]]
        data = str(r["Data"])[:10] if r["Data"] else None
        for texto in str(r["Comissões"] or "").split(","):
            if texto.strip():
                c = b.comissao_inscricao(texto)
                b.vinculo(p, c, cargo, status, "SEM_MARCACAO", data=data,
                          obs=f"Inscrição pelo formulário em {data[8:10]}/{data[5:7]}/{data[:4]}" if data else None)

    b.resolver_diretoria()
    return b


def gerar_sql(b):
    out = ["BEGIN;", "SET client_min_messages = warning;"]
    out.append(f"""
CREATE TEMP TABLE imp_unidade AS SELECT id FROM unidade WHERE nome = {q(UNIDADE)} AND tipo = 'SUBSECAO';
DO $$ BEGIN IF (SELECT count(*) FROM imp_unidade) <> 1 THEN
  RAISE EXCEPTION 'Subseção {UNIDADE} não encontrada'; END IF; END $$;
CREATE TEMP TABLE imp_comissao (chave text PRIMARY KEY, nome text, status text, id bigint, nova boolean DEFAULT false);
CREATE TEMP TABLE imp_pessoa (idx int PRIMARY KEY, nome text, tipo text, oab text, cpf text, email text,
  tel text, licenciado boolean, id bigint, nova boolean DEFAULT false);
CREATE TEMP TABLE imp_vinculo (n serial, idx int, chave text, cargo text, status text, contato text,
  data timestamp, obs text, id bigint);""")

    for chave, c in b.comissoes.items():
        out.append(f"INSERT INTO imp_comissao (chave, nome, status) VALUES ({q(chave)}, {q(c['nome'])}, {q(c['status'])});")
    for p in b.pessoas:
        out.append("INSERT INTO imp_pessoa (idx, nome, tipo, oab, cpf, email, tel, licenciado) VALUES "
                   f"({p['idx']}, {q(p['nome'])}, {q(p['tipo'])}, {q(p['oab'])}, {q(p['cpf'])}, {q(p['email'])}, "
                   f"{q(p['tel'])}, {q(p['licenciado'])});")
    # diretoria primeiro, para ocupar os cargos antes dos demais
    ordem = sorted(b.vinculos.values(), key=lambda v: (v["cargo"] not in DIRETORIA, v["status"] != "APROVADO"))
    for v in ordem:
        out.append("INSERT INTO imp_vinculo (idx, chave, cargo, status, contato, data, obs) VALUES "
                   f"({v['p']['idx']}, {q(v['comissao'])}, {q(v['cargo'])}, {q(v['status'])}, {q(v['contato'])}, "
                   f"{q(v['data'])}, {q(v['obs'])});")

    out.append("""
-- comissoes ------------------------------------------------------------------
UPDATE imp_comissao i SET id = c.id FROM comissao c
 WHERE c.unidade_id = (SELECT id FROM imp_unidade) AND c.nome_normalizado = i.chave;
WITH novas AS (
  INSERT INTO comissao (unidade_id, nome, nome_normalizado, status_diretoria, status_diretoria_manual)
  SELECT (SELECT id FROM imp_unidade), nome, chave, COALESCE(status, 'FALTA_INTEGRANTES'), COALESCE(status = 'SEM_CONTATO', false)
    FROM imp_comissao WHERE id IS NULL
  RETURNING id, nome_normalizado)
UPDATE imp_comissao i SET id = n.id, nova = true FROM novas n WHERE n.nome_normalizado = i.chave;

-- pessoas: OAB, depois CPF, depois nome (so cadastros sem documento) ------------
UPDATE imp_pessoa i SET id = p.id FROM pessoa p
 WHERE i.oab IS NOT NULL AND p.oab_numero = i.oab AND p.oab_uf = 'DF';
UPDATE imp_pessoa i SET id = p.id FROM pessoa p
 WHERE i.id IS NULL AND i.cpf IS NOT NULL AND p.cpf = i.cpf;
UPDATE imp_pessoa i SET id = p.id FROM pessoa p
 WHERE i.id IS NULL AND lower(p.nome_completo) = lower(i.nome)
   AND (i.oab IS NULL OR p.oab_numero IS NULL) AND (i.cpf IS NULL OR p.cpf IS NULL);
-- completa dados que faltam em cadastros ja existentes, sem sobrescrever
UPDATE pessoa p SET
  cpf = COALESCE(p.cpf, CASE WHEN NOT EXISTS (SELECT 1 FROM pessoa x WHERE x.cpf = i.cpf) THEN i.cpf END),
  oab_numero = COALESCE(p.oab_numero, CASE WHEN NOT EXISTS (SELECT 1 FROM pessoa x WHERE x.oab_numero = i.oab
                                            AND x.oab_uf = 'DF') THEN i.oab END),
  email = COALESCE(p.email, i.email), telefone = COALESCE(p.telefone, i.tel), atualizado_em = now()
  FROM imp_pessoa i WHERE i.id = p.id;
ALTER TABLE imp_pessoa ADD COLUMN novo_id bigint;
WITH novas AS (
  INSERT INTO pessoa (nome_completo, cpf, oab_numero, oab_uf, email, telefone, tipo, licenciado_oab)
  SELECT nome, cpf, oab, 'DF', email, tel, tipo, licenciado FROM imp_pessoa WHERE id IS NULL ORDER BY idx
  RETURNING id, cpf, oab_numero, nome_completo)
UPDATE imp_pessoa i SET id = n.id, nova = true FROM novas n
 WHERE i.id IS NULL AND n.nome_completo = i.nome
   AND n.cpf IS NOT DISTINCT FROM i.cpf AND n.oab_numero IS NOT DISTINCT FROM i.oab;
DO $$ BEGIN IF EXISTS (SELECT 1 FROM imp_pessoa WHERE id IS NULL) THEN
  RAISE EXCEPTION 'Pessoas sem correspondencia apos a insercao'; END IF; END $$;

-- vinculos -------------------------------------------------------------------
DO $$
DECLARE r record; cargo_final text; obs_final text; novo bigint;
BEGIN
  FOR r IN SELECT v.*, p.id AS pessoa_id, c.id AS comissao_id
             FROM imp_vinculo v JOIN imp_pessoa p ON p.idx = v.idx JOIN imp_comissao c ON c.chave = v.chave
            ORDER BY v.n LOOP
    IF EXISTS (SELECT 1 FROM vinculo_comissao x WHERE x.pessoa_id = r.pessoa_id AND x.comissao_id = r.comissao_id) THEN
      CONTINUE;
    END IF;
    cargo_final := r.cargo; obs_final := r.obs;
    IF r.status = 'APROVADO' AND r.cargo IN ('PRESIDENTE','VICE_PRESIDENTE','SECRETARIO_GERAL','SECRETARIO_ADJUNTO')
       AND EXISTS (SELECT 1 FROM vinculo_comissao x WHERE x.comissao_id = r.comissao_id AND x.cargo = r.cargo
                   AND x.status = 'APROVADO') THEN
      cargo_final := 'MEMBRO';
      obs_final := concat_ws(' | ', r.obs, 'Na planilha consta em cargo de diretoria já ocupado no sistema. Conferir.');
    END IF;
    INSERT INTO vinculo_comissao (pessoa_id, comissao_id, cargo, status, status_contato, data_inscricao,
                                  data_aprovacao, origem, observacoes)
    VALUES (r.pessoa_id, r.comissao_id, cargo_final, r.status, r.contato, COALESCE(r.data, now()),
            CASE WHEN r.status = 'APROVADO' THEN now() END, 'IMPORTACAO', obs_final)
    RETURNING id INTO novo;
    UPDATE imp_vinculo SET id = novo WHERE n = r.n;
  END LOOP;
END $$;

-- status da diretoria (automatico, quando nao for manual) -------------------------
UPDATE comissao c SET status_diretoria = CASE WHEN (
    SELECT count(DISTINCT cargo) FROM vinculo_comissao v WHERE v.comissao_id = c.id AND v.status = 'APROVADO'
       AND v.cargo IN ('PRESIDENTE','VICE_PRESIDENTE','SECRETARIO_GERAL','SECRETARIO_ADJUNTO')) = 4
    THEN 'OK' ELSE 'FALTA_INTEGRANTES' END, atualizado_em = now()
 WHERE c.id IN (SELECT id FROM imp_comissao) AND NOT c.status_diretoria_manual;

-- auditoria --------------------------------------------------------------------
INSERT INTO auditoria (entidade, entidade_id, acao, dados_depois)
SELECT 'Comissao', id, 'CRIACAO', '{"origem":"IMPORTACAO"}'::jsonb FROM imp_comissao WHERE nova;
INSERT INTO auditoria (entidade, entidade_id, acao, dados_depois)
SELECT 'Pessoa', id, 'CRIACAO', '{"origem":"IMPORTACAO"}'::jsonb FROM imp_pessoa WHERE nova;
INSERT INTO auditoria (entidade, entidade_id, acao, dados_depois)
SELECT 'VinculoComissao', id, 'CRIACAO', '{"origem":"IMPORTACAO"}'::jsonb FROM imp_vinculo WHERE id IS NOT NULL;

SELECT 'comissoes novas' AS item, count(*) FROM imp_comissao WHERE nova
UNION ALL SELECT 'pessoas novas', count(*) FROM imp_pessoa WHERE nova
UNION ALL SELECT 'pessoas ja existentes', count(*) FROM imp_pessoa WHERE NOT nova
UNION ALL SELECT 'vinculos novos', count(*) FROM imp_vinculo WHERE id IS NOT NULL
UNION ALL SELECT 'vinculos ja existentes', count(*) FROM imp_vinculo WHERE id IS NULL;
COMMIT;""")
    return "\n".join(out)


def main():
    if len(sys.argv) != 4:
        print(__doc__)
        sys.exit(1)
    b = carregar(sys.argv[1], sys.argv[2])
    with open(sys.argv[3], "w", encoding="utf-8") as f:
        f.write(gerar_sql(b))
    tipos = Counter(p["tipo"] for p in b.pessoas)
    vinc = Counter((v["status"], v["cargo"]) for v in b.vinculos.values())
    print("Comissões:", len(b.comissoes))
    print("Pessoas únicas:", len(b.pessoas), dict(tipos))
    print("  sem nenhum documento:", sum(1 for p in b.pessoas if not p["cpf"] and not p["oab"]))
    print("Vínculos:", len(b.vinculos), dict(sorted(vinc.items())))
    print("Avisos:", dict(b.avisos))
    print("Conflitos de cargo de diretoria (comissão, cargo, nomes):")
    for c in b.conflitos:
        print("  ", c)


if __name__ == "__main__":
    main()

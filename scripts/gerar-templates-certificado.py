#!/usr/bin/env python3
"""
Gera os modelos de fabrica do editor visual de certificados (JSON v1) em
src/main/resources/certificados/templates/, mais o templates.json com nome, categoria e descricao.

O Classico vem de certificados/exemplos/classico.json (o mesmo da previa do editor). Rode de novo depois de mudar
um modelo aqui: na subida o sistema atualiza os modelos de fabrica e guarda a versao anterior no historico.

    python3 scripts/gerar-templates-certificado.py
"""
import json
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent / "src/main/resources/certificados"
SAIDA = RAIZ / "templates"

NAVY = "#0b1b3f"
TEAL = "#12a594"
CINZA = "#5b6475"

PAISAGEM = {"largura": 297, "altura": 210, "orientacao": "PAISAGEM"}
RETRATO = {"largura": 210, "altura": 297, "orientacao": "RETRATO"}


def caixa(x, y, w, h):
    return {"x": x, "y": y, "largura": w, "altura": h}


def texto(id_, nome, x, y, w, h, t, fonte="Inter", tamanho=11, **estilo):
    props = {"texto": t, "fonte": fonte, "tamanho": tamanho}
    props.update(estilo)
    return {"id": id_, "nome": nome, "tipo": "texto", **caixa(x, y, w, h), "props": props}


def ret(id_, nome, x, y, w, h, cor, travado=True, **extra):
    e = {"id": id_, "nome": nome, "tipo": "forma", **caixa(x, y, w, h),
         "props": {"forma": "retangulo", "preenchimento": cor, **extra}}
    if travado:
        e["travado"] = True
    return e


def linha(id_, nome, x, y, w, cor, espessura=0.3):
    return {"id": id_, "nome": nome, "tipo": "forma", **caixa(x, y, w, 0),
            "props": {"forma": "linha", "borda": cor, "espessura": espessura}}


def logo(id_, nome, x, y, w, h, chave):
    return {"id": id_, "nome": nome, "tipo": "logotipo", **caixa(x, y, w, h),
            "props": {"chave": chave, "ajuste": "conter"}}


def qr(x, y, lado, cor="#111827"):
    return {"id": "qr", "nome": "QR code de validação", "tipo": "qrcode", **caixa(x, y, lado, lado),
            "props": {"conteudo": "{{certificado.urlValidacao}}", "cor": cor}}


def assinaturas(x, y, w, h, fonte="Inter", tamanho=9.5, cor=NAVY, linha_cor=None, alinhamento="centro"):
    props = {"fonte": fonte, "tamanho": tamanho, "cor": cor, "alinhamento": alinhamento,
             "mostrarImagem": True, "mostrarCargo": True}
    if linha_cor:
        props["corLinha"] = linha_cor
    return {"id": "assinaturas", "nome": "Assinaturas do evento", "tipo": "assinaturas", **caixa(x, y, w, h),
            "props": props}


def nome(x, y, w, h, fonte, tamanho, cor, minimo, alinhamento="centro", **estilo):
    return texto("nome", "Nome do participante", x, y, w, h, "{{participante.nome}}", fonte, tamanho, cor=cor,
                 alinhamento=alinhamento, vertical="meio", ajuste="reduzir", tamanhoMinimo=minimo, quebrar=False,
                 **estilo)


def corpo(x, y, w, h, fonte, tamanho, cor, alinhamento="centro", entrelinha=1.5, minimo=9):
    e = texto("corpo", "Texto do certificado", x, y, w, h, "{{certificado.texto}}", fonte, tamanho, cor=cor,
              alinhamento=alinhamento, vertical="meio", entrelinha=entrelinha, ajuste="reduzir",
              tamanhoMinimo=minimo)
    return e


def limpar(e):
    """Tira chaves nulas (o helper aceita None para facilitar)."""
    e["props"] = {k: v for k, v in e["props"].items() if v is not None}
    return e


# Textos que quem configura o evento pode trocar quando o modelo estiver no modo "so conteudo".
EDITAVEIS = {"titulo", "subtitulo", "intro", "conferido", "titulo-verso"}


def pagina(id_, nome_, fundo, elementos):
    for e in elementos:
        if e["id"] in EDITAVEIS and e["tipo"] == "texto":
            e["editavel"] = True
    return {"id": id_, "nome": nome_, "fundo": fundo, "elementos": [limpar(e) for e in elementos]}


def design(pag, *paginas):
    return {"versao": 1, "pagina": pag, "paginas": list(paginas)}


def verso_programacao(pag, cor_titulo, cab_fundo, cab_texto, fundo="#ffffff", moldura=None):
    w, h = pag["largura"], pag["altura"]
    els = []
    if moldura:
        els.append({"id": "moldura-verso", "nome": "Moldura", "tipo": "moldura", **caixa(0, 0, w, h),
                    "travado": True, "props": {"chave": moldura[0], "cor": moldura[1]}})
    els += [
        texto("titulo-verso", "Título do verso", 22, 18, w - 44, 10, "Programação", "Inter", 18, peso=700,
              cor=cor_titulo, vertical="meio"),
        texto("evento-verso", "Nome do evento", 22, 29, w - 44, 7, "{{evento.titulo}} · {{evento.periodo}}",
              "Inter", 10, cor=CINZA, vertical="meio"),
        {"id": "programacao", "nome": "Programação do evento", "tipo": "programacao",
         **caixa(22, 42, w - 44, h - 70),
         "props": {"fonte": "Inter", "tamanho": 9.5, "cor": "#111827", "corCabecalho": cab_fundo,
                   "corTextoCabecalho": cab_texto, "corLinhas": "#d6dce6"}},
        texto("codigo-verso", "Código de validação", 22, h - 18, w - 44, 6,
              "Certificado {{certificado.codigo}} · confira em {{certificado.urlValidacao}}", "Inter", 8, cor=CINZA,
              vertical="meio"),
    ]
    return pagina("verso", "Verso", {"tipo": "cor", "cor": fundo}, els)


def moderno():
    p = PAISAGEM
    frente = pagina("frente", "Frente", {"tipo": "cor", "cor": "#ffffff"}, [
        ret("faixa", "Faixa lateral", 0, 0, 80, 210, NAVY),
        ret("filete", "Filete", 80, 0, 2, 210, TEAL),
        logo("logo", "Logotipo para fundo escuro", 12, 16, 56, 20, "unidade.logoFundoEscuro"),
        texto("unidade", "Unidade", 12, 44, 62, 12, "{{unidade.descricao}}", "Montserrat", 8.5, peso=600,
              cor="#3dd6c3", maiusculas=True, espacamento=0.15, entrelinha=1.3),
        texto("titulo", "Título", 12, 58, 64, 26, "Certificado", "Inter", 26, peso=700, cor="#ffffff",
              entrelinha=1.05),
        ret("fundo-qr", "Fundo do QR code", 10.5, 155.5, 27, 27, "#ffffff", raio=1),
        qr(12, 157, 24, NAVY),
        texto("codigo", "Código de validação", 12, 185, 62, 5, "Código {{certificado.codigo}}", "Inter", 7,
              cor="#c9d2e3"),
        texto("intro", "Certificamos que", 96, 34, 183, 7, "Certificamos que", "Inter", 11, peso=600,
              cor="#0e7c70", maiusculas=True, espacamento=0.18, vertical="meio"),
        nome(96, 43, 183, 16, "Inter", 28, NAVY, 10, alinhamento="esquerda", peso=700),
        corpo(96, 63, 183, 40, "Inter", 12.5, "#111827", alinhamento="esquerda", entrelinha=1.55),
        texto("data", "Local e data", 96, 107, 183, 7, "{{unidade.cidade}}, {{certificado.dataEmissao}}.",
              "Inter", 10.5, cor=CINZA, vertical="meio"),
        assinaturas(96, 124, 183, 32, tamanho=10, cor="#111827", linha_cor=TEAL, alinhamento="esquerda"),
        texto("url", "Endereço de validação", 96, 162, 183, 5,
              "Autenticidade: {{certificado.urlValidacao}}", "Inter", 7, cor=CINZA),
        logo("parceiros", "Parceiros do evento", 96, 178, 183, 14, "evento.parceiros"),
    ])
    return design(p, frente, verso_programacao(p, NAVY, "#e7f6f4", NAVY))


def institucional():
    p = PAISAGEM
    frente = pagina("frente", "Frente", {"tipo": "cor", "cor": "#ffffff"}, [
        ret("linha-topo", "Linha do topo", 0, 29, 297, 1.2, TEAL),
        logo("logo", "Logotipo da unidade", 16, 6, 90, 18, "unidade.logo"),
        texto("unidade", "Unidade", 121, 9, 160, 12, "{{unidade.descricao}}", "Inter", 9.5, peso=600, cor=NAVY,
              maiusculas=True, espacamento=0.2, alinhamento="direita", vertical="meio"),
        texto("titulo", "Título", 28, 42, 241, 15, "CERTIFICADO", "Inter", 32, peso=700, cor=NAVY,
              alinhamento="centro", vertical="meio", espacamento=0.18, quebrar=False),
        texto("intro", "Certifica que", 28, 59, 241, 7, "A {{unidade.descricao}} certifica que", "Inter", 12,
              cor=CINZA, alinhamento="centro", vertical="meio"),
        nome(28, 68, 241, 15, "Inter", 26, NAVY, 14, peso=700),
        corpo(38, 86, 221, 32, "Inter", 12.5, "#111827"),
        texto("data", "Local e data", 28, 121, 241, 7, "{{unidade.cidade}}, {{certificado.dataEmissao}}.",
              "Inter", 11, cor=CINZA, alinhamento="centro", vertical="meio"),
        assinaturas(40, 136, 217, 32, tamanho=10, cor="#111827", linha_cor=NAVY),
        ret("base", "Faixa de baixo", 0, 184, 297, 26, "#f4f7fb"),
        ret("linha-base", "Linha de baixo", 0, 184, 297, 1.2, NAVY),
        qr(14, 188, 19, NAVY),
        texto("validacao", "Texto de validação", 40, 191, 140, 12,
              "Para conferir a autenticidade, acesse {{certificado.urlValidacao}} ou leia o QR code. "
              "Código {{certificado.codigo}}.", "Inter", 7.5, cor=CINZA, vertical="meio"),
        logo("parceiros", "Parceiros do evento", 188, 189, 95, 15, "evento.parceiros"),
    ])
    return design(p, frente)


def minimalista():
    p = PAISAGEM
    frente = pagina("frente", "Frente", {"tipo": "cor", "cor": "#ffffff"}, [
        texto("titulo", "Título", 30, 32, 160, 8, "Certificado de participação", "Inter", 11, peso=600,
              cor="#0d9488", maiusculas=True, espacamento=0.28, vertical="meio"),
        logo("logo", "Logotipo da unidade", 207, 26, 60, 18, "unidade.logo"),
        nome(30, 50, 237, 24, "Playfair Display", 36, "#0f172a", 18, alinhamento="esquerda"),
        linha("linha-nome", "Linha", 30, 80, 40, "#0d9488", 0.6),
        corpo(30, 88, 205, 36, "Inter", 12, "#374151", alinhamento="esquerda", entrelinha=1.6),
        texto("data", "Local e data", 30, 130, 160, 6, "{{unidade.cidade}}, {{certificado.dataEmissao}}",
              "Inter", 9.5, cor="#6b7280", vertical="meio"),
        assinaturas(30, 148, 180, 30, tamanho=9, cor="#111827", linha_cor="#d1d5db", alinhamento="esquerda"),
        qr(245, 156, 22, "#0f172a"),
        texto("codigo", "Código de validação", 190, 180, 77, 5, "{{certificado.codigo}}", "Inter", 7,
              cor="#9ca3af", alinhamento="direita", espacamento=0.08),
    ])
    return design(p, frente)


def moldura_dourada():
    p = PAISAGEM
    ouro, escuro = "#b08d57", "#3f2d14"
    frente = pagina("frente", "Frente", {"tipo": "cor", "cor": "#fffdf7"}, [
        {"id": "moldura", "nome": "Moldura", "tipo": "moldura", **caixa(0, 0, 297, 210), "travado": True,
         "props": {"chave": "art-deco", "cor": ouro}},
        logo("logo", "Logotipo da unidade", 123.5, 24, 50, 15, "unidade.logo"),
        texto("titulo", "Título", 40, 43, 217, 18, "Certificado", "Playfair Display", 38, peso=700,
              cor="#8a6a35", alinhamento="centro", vertical="meio", quebrar=False),
        texto("subtitulo", "Subtítulo", 40, 62, 217, 7, "de participação", "Montserrat", 9, peso=600, cor=ouro,
              maiusculas=True, espacamento=0.4, alinhamento="centro", vertical="meio"),
        texto("conferido", "Conferido a", 40, 75, 217, 8, "Conferido a", "EB Garamond", 14, italico=True,
              cor="#4b5563", alinhamento="centro", vertical="meio"),
        nome(45, 84, 207, 24, "Great Vibes", 48, escuro, 22, espacoPalavras=0.12, entrelinha=1.1),
        corpo(50, 112, 197, 25, "EB Garamond", 13, "#374151", entrelinha=1.45),
        texto("data", "Local e data", 50, 139, 197, 6, "{{unidade.cidade}}, {{certificado.dataEmissao}}",
              "EB Garamond", 11, italico=True, cor="#6b7280", alinhamento="centro", vertical="meio"),
        assinaturas(52, 149, 193, 30, fonte="EB Garamond", tamanho=10.5, cor=escuro, linha_cor=ouro),
        qr(252, 162, 18, escuro),
        texto("codigo", "Código de validação", 40, 184, 217, 5,
              "Código {{certificado.codigo}} · {{certificado.urlValidacao}}", "Montserrat", 6.5, cor="#8a6a35",
              alinhamento="centro", vertical="meio"),
    ])
    return design(p, frente)


def retrato_palestrante():
    p = RETRATO
    navy, teal = "#0f1f3d", "#14b8a6"
    frente = pagina("frente", "Frente", {"tipo": "cor", "cor": "#ffffff"}, [
        ret("faixa", "Faixa do topo", 0, 0, 210, 70, navy),
        ret("acento", "Filete", 0, 70, 210, 2, teal),
        logo("logo", "Logotipo para fundo escuro", 20, 16, 70, 22, "unidade.logoFundoEscuro"),
        texto("titulo", "Título", 20, 43, 170, 12, "CERTIFICADO", "Montserrat", 22, peso=700, cor="#ffffff",
              espacamento=0.2, vertical="meio", quebrar=False),
        texto("subtitulo", "Subtítulo", 20, 56, 170, 7, "de palestrante", "Montserrat", 10, peso=500,
              cor="#5eead4", maiusculas=True, espacamento=0.3, vertical="meio"),
        texto("intro", "Certificamos que", 20, 92, 170, 8, "Certificamos que", "EB Garamond", 14, italico=True,
              cor="#4b5563", alinhamento="centro", vertical="meio"),
        nome(20, 102, 170, 22, "Playfair Display", 30, navy, 10, peso=700),
        corpo(25, 130, 160, 50, "Inter", 12, "#1f2937", entrelinha=1.55),
        texto("data", "Local e data", 20, 186, 170, 7, "{{unidade.cidade}}, {{certificado.dataEmissao}}.",
              "Inter", 10, cor="#6b7280", alinhamento="centro", vertical="meio"),
        assinaturas(20, 204, 170, 36, tamanho=9.5, cor="#111827", linha_cor=navy),
        linha("separador", "Linha", 20, 255, 170, "#e5e7eb", 0.3),
        qr(20, 262, 22, navy),
        texto("validacao", "Texto de validação", 47, 265, 90, 14,
              "Confira em {{certificado.urlValidacao}}\nCódigo {{certificado.codigo}}", "Inter", 7.5,
              cor="#6b7280", vertical="meio", entrelinha=1.4),
        logo("parceiros", "Parceiros do evento", 140, 264, 50, 16, "evento.parceiros"),
    ])
    return design(p, frente)


# Texto do termo de posse (OAB/DF). Os trechos fixos podem ser trocados no modo "so conteudo" (outra seccional).
CORPO_POSSE = (
    "{{posse.data | extenso}}, perante a Presidente da {{unidade.descricao}} - OAB/DF, compareceu o(a) senhor(a) "
    "<b>{{participante.nome}}</b>, que subscreve o presente Termo, para tomar posse na "
    "<b>{{posse.comissao | maiusculas}}</b> da {{unidade.descricao}} – OAB/DF, {{posse.mandato}}, que prestou o "
    "compromisso legal, previsto no artigo 53 do Regulamento Geral do Estatuto da Advocacia e da OAB; "
    "<i>“Prometo manter, defender e cumprir os princípios e finalidades da OAB, exercer com dedicação e ética as "
    "atribuições que me são delegadas e pugnar pela dignidade, independência, prerrogativas e valorização da "
    "advocacia”</i>. Após isso, a Presidente declarou empossado(a), sendo lavrado e assinado o presente termo."
)


def termo_posse():
    """Termo de posse em comissao: A4 em pe, como o documento da OAB/DF (Carta reposicionada na proporcao)."""
    p = RETRATO
    preto, borda = "#111827", "#404040"
    serifada = "EB Garamond"
    frente = pagina("frente", "Frente", {"tipo": "cor", "cor": "#ffffff"}, [
        {"id": "borda", "nome": "Borda da página", "tipo": "forma", **caixa(8.5, 8.5, 193, 280), "travado": True,
         "props": {"forma": "retangulo", "borda": borda, "espessura": 0.26}},
        logo("logo", "Logotipo da unidade", 89.5, 22, 31, 16.5, "unidade.logo"),
        texto("cabecalho", "Cabeçalho", 20, 44, 170, 15,
              "ORDEM DOS ADVOGADOS DO BRASIL\nCONSELHO SECCIONAL DO DISTRITO FEDERAL\n"
              "{{unidade.descricao | maiusculas}}", "Inter", 10, peso=700, cor=preto, alinhamento="centro",
              entrelinha=1.2, vertical="meio"),
        texto("titulo", "Título", 20, 68, 170, 9, "TERMO DE POSSE", serifada, 15, peso=700, cor=preto,
              alinhamento="centro", vertical="meio", quebrar=False),
        texto("corpo", "Texto do termo", 25, 82, 160, 70, CORPO_POSSE, serifada, 12, cor=preto,
              alinhamento="justificado", entrelinha=1.5, recuoPrimeiraLinha=12.7, ajuste="reduzir",
              tamanhoMinimo=9),
        {"id": "assinatura-presidente", "nome": "Assinatura da presidente", "tipo": "assinatura",
         **caixa(30, 150, 72, 40),
         "props": {"indice": 1, "fonte": serifada, "tamanho": 12, "peso": 400, "cor": preto, "alinhamento": "centro",
                   "corLinha": preto, "mostrarImagem": True, "mostrarCargo": True}},
        linha("linha-empossado", "Linha do empossado(a)", 125, 182.5, 56, preto, 0.25),
        texto("empossado", "Empossado(a)", 115, 184, 76, 6, "Empossado(a)", serifada, 12, cor=preto,
              alinhamento="centro", vertical="meio"),
        # validacao: o documento original nao tem; fica oculta (reexiba as duas camadas no editor para usar)
        {**qr(20, 266, 16, borda), "oculto": True},
        {**texto("validacao", "Texto de validação", 39, 268, 150, 12,
                 "Confira a autenticidade em {{certificado.urlValidacao}}\nCódigo {{certificado.codigo}}", "Inter",
                 7, cor="#6b7280", vertical="meio", entrelinha=1.4), "oculto": True},
    ])
    for e in frente["elementos"]:
        if e["tipo"] == "texto":
            e["editavel"] = True
    return design(p, frente)


MODELOS = [
    ("classico", "Clássico", "PARTICIPACAO", "Moldura clássica, nome manuscrito e programação no verso.", None),
    ("moderno", "Moderno", "PARTICIPACAO", "Faixa lateral azul-marinho com o QR code e programação no verso.",
     moderno),
    ("institucional", "Institucional", "PARTICIPACAO",
     "Logotipo no topo, texto centralizado e faixa de validação no rodapé.", institucional),
    ("minimalista", "Minimalista", "PARTICIPACAO", "Muito espaço em branco, nome em destaque e um toque de cor.",
     minimalista),
    ("moldura-dourada", "Moldura dourada", "PARTICIPACAO",
     "Moldura art déco dourada, tipografia serifada e nome manuscrito.", moldura_dourada),
    ("retrato-palestrante", "Retrato para palestrante", "PALESTRANTE",
     "Página em pé com faixa no topo, para palestrantes e convidados.", retrato_palestrante),
    ("termo-posse", "Termo de posse", "POSSE",
     "Termo de posse em comissão: texto de ata, assinatura da presidente e linha do empossado(a).", termo_posse),
]


def main():
    SAIDA.mkdir(exist_ok=True)
    indice = []
    for chave, nome_, categoria, descricao, fn in MODELOS:
        if fn is None:
            d = json.loads((RAIZ / "exemplos/classico.json").read_text())
            for p in d["paginas"]:
                for e in p["elementos"]:
                    if e["id"] in EDITAVEIS and e["tipo"] == "texto":
                        e["editavel"] = True
        else:
            d = fn()
        (SAIDA / f"{chave}.json").write_text(json.dumps(d, ensure_ascii=False, indent=1) + "\n")
        indice.append({"chave": chave, "nome": nome_, "categoria": categoria, "descricao": descricao,
                       "orientacao": d["pagina"]["orientacao"]})
    (SAIDA / "templates.json").write_text(json.dumps(indice, ensure_ascii=False, indent=1) + "\n")
    print(f"{len(indice)} modelos em {SAIDA}")


if __name__ == "__main__":
    main()

/* Gerado por nexordem_front/scripts/gerar-render-certificado.mjs: nao edite aqui. Fonte: src/app/features/certificados/render. sha256-fontes: 0b0f903d7ccbb7a5f63a0db71f6c72ad2b7c1ed4d288f68d04dfa2d76d9296f7 */
(() => {
  // src/app/features/certificados/render/design-certificado.ts
  var FONTES_CERTIFICADO = [
    {
      familia: "Playfair Display",
      generica: "serif",
      arquivos: [
        { arquivo: "PlayfairDisplay-400-normal.woff2", peso: "400", estilo: "normal" },
        { arquivo: "PlayfairDisplay-700-normal.woff2", peso: "700", estilo: "normal" },
        { arquivo: "PlayfairDisplay-400-italic.woff2", peso: "400", estilo: "italic" },
        { arquivo: "PlayfairDisplay-700-italic.woff2", peso: "700", estilo: "italic" }
      ]
    },
    {
      familia: "EB Garamond",
      generica: "serif",
      arquivos: [
        { arquivo: "EBGaramond-400-normal.woff2", peso: "400", estilo: "normal" },
        { arquivo: "EBGaramond-600-normal.woff2", peso: "600", estilo: "normal" },
        { arquivo: "EBGaramond-400-italic.woff2", peso: "400", estilo: "italic" }
      ]
    },
    {
      familia: "Great Vibes",
      generica: "cursive",
      arquivos: [{ arquivo: "GreatVibes-400-normal.woff2", peso: "400", estilo: "normal" }]
    },
    {
      familia: "Montserrat",
      generica: "sans-serif",
      arquivos: [
        { arquivo: "Montserrat-400-normal.woff2", peso: "400", estilo: "normal" },
        { arquivo: "Montserrat-500-normal.woff2", peso: "500", estilo: "normal" },
        { arquivo: "Montserrat-600-normal.woff2", peso: "600", estilo: "normal" },
        { arquivo: "Montserrat-700-normal.woff2", peso: "700", estilo: "normal" },
        { arquivo: "Montserrat-400-italic.woff2", peso: "400", estilo: "italic" }
      ]
    },
    {
      familia: "Inter",
      generica: "sans-serif",
      arquivos: [
        { arquivo: "Inter-400-normal.woff2", peso: "400", estilo: "normal" },
        { arquivo: "Inter-600-normal.woff2", peso: "600", estilo: "normal" },
        { arquivo: "Inter-700-normal.woff2", peso: "700", estilo: "normal" },
        { arquivo: "Inter-400-italic.woff2", peso: "400", estilo: "italic" }
      ]
    }
  ];

  // src/app/features/certificados/render/render-certificado.ts
  var COR = /^#(?:[0-9a-f]{3,4}|[0-9a-f]{6}|[0-9a-f]{8})$/i;
  function cor(v, padrao) {
    return v && COR.test(v) ? v : padrao;
  }
  var ESTILO_FONTES = "nx-cert-fontes";
  var ESTILO_EXTRAS = "nx-cert-fontes-extras";
  var ESTILO_BASE = "nx-cert-base";
  var CSS_BASE = `
.nx-cert-pagina{position:relative;overflow:hidden;box-sizing:border-box;break-after:page;page-break-after:always;
  -webkit-print-color-adjust:exact;print-color-adjust:exact;background:transparent}
.nx-cert-pagina:last-child{break-after:auto;page-break-after:auto}
.nx-cert-fundo{position:absolute;inset:0}
.nx-cert-fundo img{display:block;width:100%;height:100%}
.nx-cert-el{position:absolute;box-sizing:border-box;transform-origin:50% 50%}
.nx-cert-texto{display:flex;flex-direction:column;overflow:hidden}
.nx-cert-texto>div{overflow-wrap:break-word;font-kerning:normal;font-variant-ligatures:common-ligatures}
.nx-cert-el img{display:block;width:100%;height:100%}
.nx-cert-ass{display:flex;flex-direction:column;justify-content:flex-end;align-items:stretch;height:100%;min-width:0}
.nx-cert-ass .nx-img{flex:1 1 auto;min-height:0;display:flex;align-items:flex-end;justify-content:center}
.nx-cert-ass .nx-img img{width:auto;max-width:100%;height:auto;max-height:100%}
.nx-cert-ass .nx-linha{border-top-style:solid;margin:0.6mm 8% 1mm}
.nx-cert-ass .nx-nome,.nx-cert-ass .nx-cargo{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.nx-cert-assinaturas{display:flex;gap:6mm;align-items:stretch}
.nx-cert-assinaturas>.nx-cert-ass{flex:1 1 0}
.nx-cert-logos{display:flex;gap:4mm;align-items:center;justify-content:center;height:100%}
.nx-cert-logos img{width:auto;height:100%;max-width:100%;object-fit:contain}
.nx-cert-programacao table{width:100%;border-collapse:collapse;table-layout:fixed}
.nx-cert-programacao th,.nx-cert-programacao td{padding:1.2mm 2mm;text-align:left;vertical-align:top;overflow-wrap:break-word}
.nx-cert-programacao th:first-child,.nx-cert-programacao td:first-child{width:22%}
.nx-cert-programacao th:last-child,.nx-cert-programacao td:last-child{width:18%;text-align:right}
`;
  function catalogo(extras = []) {
    return [...FONTES_CERTIFICADO, ...extras];
  }
  function familiaCss(fonte, extras = []) {
    const todas = catalogo(extras);
    const f = todas.find((x) => x.familia === fonte) ?? todas.find((x) => x.familia === "Inter");
    return `"${f.familia.replace(/["\\]/g, "")}", ${f.generica}`;
  }
  function cssFontes(urlFontes) {
    return FONTES_CERTIFICADO.flatMap(
      (f) => f.arquivos.map(
        (a) => `@font-face{font-family:"${f.familia}";src:url("${urlFontes}/${a.arquivo}") format("woff2");font-weight:${a.peso};font-style:${a.estilo};font-display:block}`
      )
    ).join("\n");
  }
  var PESO = /^\d{3}( \d{3})?$/;
  function cssFontesExtras(extras, recurso) {
    return extras.flatMap(
      (f) => f.arquivos.filter((a) => a.arquivo.startsWith("fonte:")).map((a) => {
        const url = recurso(a.arquivo).replace(/["\\\n]/g, "");
        const peso = PESO.test(a.peso) ? a.peso : "400";
        const estilo2 = a.estilo === "italic" ? "italic" : "normal";
        return `@font-face{font-family:"${f.familia.replace(/["\\]/g, "")}";src:url("${url}");font-weight:${peso};font-style:${estilo2};font-display:block}`;
      })
    ).join("\n");
  }
  function estilo(doc, id, css) {
    let el = doc.getElementById(id);
    if (!el) {
      el = doc.createElement("style");
      el.id = id;
      doc.head.appendChild(el);
    }
    if (el.textContent !== css) {
      el.textContent = css;
    }
  }
  async function renderizarCertificado(design, alvo, opcoes) {
    const doc = opcoes.documento ?? alvo.ownerDocument;
    const extras = design.fontes ?? [];
    estilo(doc, ESTILO_FONTES, cssFontes(opcoes.urlFontes));
    estilo(doc, ESTILO_EXTRAS, cssFontesExtras(extras, opcoes.recurso));
    estilo(doc, ESTILO_BASE, CSS_BASE);
    const o = {
      ...opcoes,
      recurso: (ref) => /^data:image\/(png|jpeg|webp|gif|svg\+xml);/.test(ref) ? ref : opcoes.recurso(ref)
    };
    const ctx = { doc, o, extras };
    const paginas = design.paginas.map((p) => pagina(ctx, design, p));
    alvo.replaceChildren(...paginas);
    await carregarFontes(doc, design, extras);
    await Promise.all(Array.from(alvo.querySelectorAll("img")).map(carregarImagem));
    return { paginas, naoCabem: ajustarTextos(alvo) };
  }
  function pagina(ctx, design, p) {
    const el = ctx.doc.createElement("div");
    el.className = "nx-cert-pagina";
    el.dataset["pagina"] = p.id;
    el.style.width = `${design.pagina.largura}mm`;
    el.style.height = `${design.pagina.altura}mm`;
    const fundo = desenharFundo(ctx, p.fundo);
    if (fundo) {
      el.appendChild(fundo);
    }
    for (const e of p.elementos) {
      if (!e.oculto) {
        el.appendChild(elemento(ctx, e));
      }
    }
    return el;
  }
  function imagem(doc, src, alt = "") {
    const img = doc.createElement("img");
    img.src = src;
    img.alt = alt;
    return img;
  }
  function desenharFundo(ctx, f) {
    if (!f) {
      return null;
    }
    const { doc, o } = ctx;
    const el = doc.createElement("div");
    el.className = "nx-cert-fundo";
    switch (f.tipo) {
      case "cor":
        el.style.backgroundColor = cor(f.cor, "#ffffff");
        break;
      case "degrade":
        el.style.backgroundImage = `linear-gradient(${Number(f.angulo) || 0}deg, ${cor(f.de, "#ffffff")}, ${cor(f.para, "#ffffff")})`;
        break;
      case "imagem": {
        const img = imagem(doc, o.recurso(f.arquivo));
        img.style.objectFit = f.ajuste === "conter" ? "contain" : "cover";
        if (f.opacidade != null) {
          img.style.opacity = String(f.opacidade);
        }
        el.appendChild(img);
        break;
      }
      case "pdf":
        if (o.modo === "pdf") {
          return null;
        }
        el.dataset["fundoPdf"] = "1";
        el.appendChild(imagem(doc, o.recurso(f.previa ?? f.arquivo)));
        break;
    }
    return el;
  }
  function elemento(ctx, e) {
    const { doc, o } = ctx;
    const el = doc.createElement("div");
    el.className = `nx-cert-el nx-cert-${e.tipo}`;
    el.dataset["elemento"] = e.id;
    el.style.left = `${e.x}mm`;
    el.style.top = `${e.y}mm`;
    el.style.width = `${e.largura}mm`;
    el.style.height = `${e.altura}mm`;
    if (e.rotacao) {
      el.style.transform = `rotate(${Number(e.rotacao)}deg)`;
    }
    if (e.opacidade != null && e.opacidade < 1) {
      el.style.opacity = String(e.opacidade);
    }
    switch (e.tipo) {
      case "texto":
        texto(ctx, el, e.props);
        break;
      case "imagem": {
        const img = imagem(doc, o.recurso(e.props.arquivo));
        img.style.objectFit = e.props.ajuste === "cobrir" ? "cover" : "contain";
        if (e.props.raio) {
          img.style.borderRadius = `${Number(e.props.raio)}mm`;
        }
        el.appendChild(img);
        break;
      }
      case "forma": {
        const p = e.props;
        if (p.forma === "linha") {
          el.style.borderTop = `${Number(p.espessura ?? 0.3)}mm solid ${cor(p.borda ?? p.preenchimento, "#000000")}`;
          el.style.height = "0";
          el.style.top = `${e.y + e.altura / 2}mm`;
        } else {
          if (p.preenchimento) {
            el.style.backgroundColor = cor(p.preenchimento, "transparent");
          }
          if (p.borda && (p.espessura ?? 0) > 0) {
            el.style.border = `${Number(p.espessura)}mm solid ${cor(p.borda, "#000000")}`;
          }
          el.style.borderRadius = p.forma === "elipse" ? "50%" : `${Number(p.raio ?? 0)}mm`;
        }
        break;
      }
      case "qrcode": {
        if (e.props.imagem) {
          el.appendChild(imagem(doc, o.recurso(e.props.imagem), "QR code de valida\xE7\xE3o"));
        } else {
          el.style.border = "0.4mm dashed #94a3b8";
        }
        break;
      }
      case "assinatura": {
        const p = e.props;
        el.appendChild(
          assinatura(
            ctx,
            { nome: p.nome ?? `Assinatura ${p.indice}`, cargo: p.cargo, imagem: p.imagem },
            p
          )
        );
        break;
      }
      case "assinaturas": {
        const p = e.props;
        el.classList.add("nx-cert-assinaturas");
        el.style.display = "flex";
        for (const item of p.itens ?? []) {
          el.appendChild(assinatura(ctx, item, p));
        }
        break;
      }
      case "logotipo": {
        const p = e.props;
        const refs = p.itens ?? (p.chave === "evento.parceiros" ? [] : [`logotipo:${p.chave}`]);
        if (refs.length === 1 && !p.itens) {
          const img = imagem(doc, o.recurso(refs[0]), "Logotipo");
          img.style.objectFit = p.ajuste === "cobrir" ? "cover" : "contain";
          el.appendChild(img);
        } else {
          const linha = doc.createElement("div");
          linha.className = "nx-cert-logos";
          refs.forEach((r) => linha.appendChild(imagem(doc, o.recurso(r), "Logotipo de parceiro")));
          el.appendChild(linha);
        }
        break;
      }
      case "moldura": {
        const orientacao = e.largura >= e.altura ? "paisagem" : "retrato";
        const ref = `moldura:${e.props.chave}:${orientacao}:${cor(e.props.cor, "#b08d57")}`;
        const img = imagem(doc, o.recurso(ref));
        img.style.objectFit = "fill";
        el.appendChild(img);
        break;
      }
      case "programacao":
        programacao(ctx, el, e.props);
        break;
    }
    return el;
  }
  var ALINHAMENTO = {
    esquerda: "left",
    centro: "center",
    direita: "right",
    justificado: "justify"
  };
  var VERTICAL = { topo: "flex-start", meio: "center", base: "flex-end" };
  function aplicarEstilo(ctx, t, p) {
    t.style.fontFamily = familiaCss(p.fonte, ctx.extras);
    t.style.fontSize = `${Number(p.tamanho)}pt`;
    t.style.fontWeight = String(Number(p.peso ?? 400));
    t.style.fontStyle = p.italico ? "italic" : "normal";
    t.style.color = cor(p.cor, "#111827");
    t.style.textAlign = ALINHAMENTO[p.alinhamento ?? "esquerda"] ?? "left";
    t.style.lineHeight = String(Number(p.entrelinha ?? 1.25));
    if (p.espacamento) {
      t.style.letterSpacing = `${Number(p.espacamento)}em`;
    }
    if (p.espacoPalavras) {
      t.style.wordSpacing = `${Number(p.espacoPalavras)}em`;
    }
    if (p.maiusculas) {
      t.style.textTransform = "uppercase";
    }
  }
  function texto(ctx, el, p) {
    el.style.justifyContent = VERTICAL[p.vertical ?? "topo"] ?? "flex-start";
    const t = ctx.doc.createElement("div");
    textoRico(ctx.doc, p.texto ?? "", t);
    aplicarEstilo(ctx, t, p);
    t.style.whiteSpace = p.quebrar === false ? "pre" : "pre-wrap";
    if (p.recuoPrimeiraLinha) {
      t.style.textIndent = `${Number(p.recuoPrimeiraLinha)}mm`;
    }
    if (p.ajuste === "reduzir") {
      el.dataset["ajuste"] = "reduzir";
      el.dataset["tamanho"] = String(p.tamanho);
      el.dataset["minimo"] = String(
        Math.min(p.tamanhoMinimo ?? Math.max(6, p.tamanho * 0.4), p.tamanho)
      );
    } else {
      el.dataset["ajuste"] = "conferir";
    }
    el.appendChild(t);
  }
  var MARCAS = { B: "b", STRONG: "b", I: "i", EM: "i", U: "u" };
  function textoRico(doc, html, alvo) {
    if (!/[<&]/.test(html)) {
      alvo.textContent = html;
      return;
    }
    const lido = new DOMParser().parseFromString(`<body>${html}</body>`, "text/html").body;
    copiar(doc, lido, alvo);
  }
  function copiar(doc, origem, destino) {
    origem.childNodes.forEach((n) => {
      if (n.nodeType === 3) {
        destino.appendChild(doc.createTextNode(n.textContent ?? ""));
      } else if (n.nodeType === 1) {
        const nome = n.tagName.toUpperCase();
        if (nome === "BR") {
          destino.appendChild(doc.createTextNode("\n"));
        } else if (MARCAS[nome]) {
          const m = doc.createElement(MARCAS[nome]);
          copiar(doc, n, m);
          destino.appendChild(m);
        } else if (nome === "DIV" || nome === "P") {
          if (destino.childNodes.length > 0) {
            destino.appendChild(doc.createTextNode("\n"));
          }
          copiar(doc, n, destino);
        } else if (nome !== "SCRIPT" && nome !== "STYLE") {
          copiar(doc, n, destino);
        }
      }
    });
  }
  function assinatura(ctx, a, p) {
    const { doc, o } = ctx;
    const bloco = doc.createElement("div");
    bloco.className = "nx-cert-ass";
    const area = doc.createElement("div");
    area.className = "nx-img";
    if (p.mostrarImagem !== false && a.imagem) {
      area.appendChild(imagem(doc, o.recurso(a.imagem), `Assinatura de ${a.nome}`));
    }
    bloco.appendChild(area);
    const linha = doc.createElement("div");
    linha.className = "nx-linha";
    linha.style.borderTopWidth = "0.25mm";
    linha.style.borderTopColor = cor(p.corLinha ?? p.cor, "#111827");
    bloco.appendChild(linha);
    const nome = doc.createElement("div");
    nome.className = "nx-nome";
    nome.textContent = a.nome;
    aplicarEstilo(ctx, nome, { ...p, alinhamento: p.alinhamento ?? "centro" });
    nome.style.fontWeight = String(Math.max(600, Number(p.peso ?? 600)));
    bloco.appendChild(nome);
    if (p.mostrarCargo !== false && a.cargo) {
      const cargo = doc.createElement("div");
      cargo.className = "nx-cargo";
      cargo.textContent = a.cargo;
      aplicarEstilo(ctx, cargo, {
        ...p,
        tamanho: Number(p.tamanho) * 0.85,
        alinhamento: p.alinhamento ?? "centro"
      });
      cargo.style.opacity = "0.8";
      bloco.appendChild(cargo);
    }
    return bloco;
  }
  function programacao(ctx, el, p) {
    const { doc } = ctx;
    el.style.overflow = "hidden";
    const tabela = doc.createElement("table");
    aplicarEstilo(ctx, tabela, p);
    const cab = doc.createElement("thead");
    const tr = doc.createElement("tr");
    for (const t of ["Data", "Atividade", "Carga"]) {
      const th = doc.createElement("th");
      th.textContent = t;
      th.style.backgroundColor = cor(p.corCabecalho, "#1f2a44");
      th.style.color = cor(p.corTextoCabecalho, "#ffffff");
      th.style.fontWeight = "600";
      tr.appendChild(th);
    }
    cab.appendChild(tr);
    tabela.appendChild(cab);
    const corpo = doc.createElement("tbody");
    (p.linhas ?? []).forEach((l, i) => {
      const linha = doc.createElement("tr");
      if (i % 2 === 1) {
        linha.style.backgroundColor = cor(p.corLinhas, "#f3f4f6");
      }
      for (let c = 0; c < 3; c++) {
        const td = doc.createElement("td");
        td.textContent = l[c] ?? "";
        linha.appendChild(td);
      }
      corpo.appendChild(linha);
    });
    tabela.appendChild(corpo);
    el.appendChild(tabela);
  }
  function carregarImagem(img) {
    if (typeof img.decode === "function") {
      return img.decode().catch(() => void 0);
    }
    return Promise.resolve();
  }
  async function carregarFontes(doc, design, extras) {
    const fontes = doc.fonts;
    if (!fontes?.load) {
      return;
    }
    const pedidos = /* @__PURE__ */ new Set();
    for (const p of design.paginas) {
      for (const e of p.elementos) {
        if (!e.oculto && "fonte" in e.props) {
          const s = e.props;
          const familia = familiaCss(s.fonte, extras).split(",")[0];
          pedidos.add(`${s.italico ? "italic" : "normal"} ${s.peso ?? 400} 16px ${familia}`);
          pedidos.add(`normal 600 16px ${familia}`);
        }
      }
    }
    await Promise.all([...pedidos].map((f) => fontes.load(f).catch(() => [])));
    await fontes.ready;
  }
  function cabe(caixa, t) {
    return t.scrollWidth <= caixa.clientWidth + 0.5 && t.offsetHeight <= caixa.clientHeight + 0.5;
  }
  function ajustarTextos(raiz) {
    const naoCabem = [];
    for (const caixa of Array.from(raiz.querySelectorAll("[data-ajuste]"))) {
      const t = caixa.firstElementChild;
      if (!t || caixa.clientHeight === 0) {
        continue;
      }
      if (caixa.dataset["ajuste"] === "conferir") {
        if (!cabe(caixa, t)) {
          naoCabem.push(caixa.dataset["elemento"] ?? "");
        }
        continue;
      }
      const max = Number(caixa.dataset["tamanho"]);
      const min = Number(caixa.dataset["minimo"]);
      t.style.fontSize = `${max}pt`;
      if (cabe(caixa, t)) {
        continue;
      }
      let lo = Math.round(min * 4);
      let hi = Math.round(max * 4);
      while (lo < hi) {
        const meio = Math.ceil((lo + hi) / 2);
        t.style.fontSize = `${meio / 4}pt`;
        if (cabe(caixa, t)) {
          lo = meio;
        } else {
          hi = meio - 1;
        }
      }
      t.style.fontSize = `${lo / 4}pt`;
      caixa.dataset["tamanhoFinal"] = String(lo / 4);
      if (!cabe(caixa, t)) {
        naoCabem.push(caixa.dataset["elemento"] ?? "");
      }
    }
    return naoCabem;
  }

  // src/app/features/certificados/render/entrada-chromium.ts
  var ORIGEM = "https://nexordem.local";
  async function renderizar(json) {
    const design = JSON.parse(json);
    const raiz = document.getElementById("raiz");
    const r = await renderizarCertificado(design, raiz, {
      urlFontes: `${ORIGEM}/fontes`,
      recurso: (ref) => `${ORIGEM}/recursos/${encodeURIComponent(ref)}`,
      modo: "pdf"
    });
    return r.paginas.length;
  }
  globalThis.NexCertificado = { renderizar };
})();

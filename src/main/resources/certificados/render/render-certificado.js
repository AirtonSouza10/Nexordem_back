/* Gerado por nexordem_front/scripts/gerar-render-certificado.mjs: nao edite aqui. Fonte: src/app/features/certificados/render. sha256-fontes: 55ea08dd179bbef24965bb703acf4424a31ebfd2d1324606f68d8529f285c0bb */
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
  var ESTILO_BASE = "nx-cert-base";
  var CSS_BASE = `
.nx-cert-pagina{position:relative;overflow:hidden;box-sizing:border-box;break-after:page;page-break-after:always;
  -webkit-print-color-adjust:exact;print-color-adjust:exact;background:transparent}
.nx-cert-pagina:last-child{break-after:auto;page-break-after:auto}
.nx-cert-fundo{position:absolute;inset:0}
.nx-cert-el{position:absolute;box-sizing:border-box;transform-origin:50% 50%}
.nx-cert-texto{display:flex;flex-direction:column;overflow:hidden}
.nx-cert-texto>div{overflow-wrap:break-word;font-kerning:normal;font-variant-ligatures:common-ligatures}
.nx-cert-el img{display:block;width:100%;height:100%}
`;
  function familiaCss(fonte) {
    const f = FONTES_CERTIFICADO.find((x) => x.familia === fonte) ?? FONTES_CERTIFICADO.find((x) => x.familia === "Inter");
    return `"${f.familia}", ${f.generica}`;
  }
  function cssFontes(urlFontes) {
    return FONTES_CERTIFICADO.flatMap(
      (f) => f.arquivos.map(
        (a) => `@font-face{font-family:"${f.familia}";src:url("${urlFontes}/${a.arquivo}") format("woff2");font-weight:${a.peso};font-style:${a.estilo};font-display:block}`
      )
    ).join("\n");
  }
  function garantirEstilos(doc, urlFontes) {
    let fontes = doc.getElementById(ESTILO_FONTES);
    const css = cssFontes(urlFontes);
    if (!fontes) {
      fontes = doc.createElement("style");
      fontes.id = ESTILO_FONTES;
      doc.head.appendChild(fontes);
    }
    if (fontes.textContent !== css) {
      fontes.textContent = css;
    }
    if (!doc.getElementById(ESTILO_BASE)) {
      const base = doc.createElement("style");
      base.id = ESTILO_BASE;
      base.textContent = CSS_BASE;
      doc.head.appendChild(base);
    }
  }
  async function renderizarCertificado(design, alvo, opcoes) {
    const doc = opcoes.documento ?? alvo.ownerDocument;
    garantirEstilos(doc, opcoes.urlFontes);
    const paginas = design.paginas.map((p) => pagina(doc, design, p, opcoes));
    alvo.replaceChildren(...paginas);
    await carregarFontes(doc, design);
    await Promise.all(Array.from(alvo.querySelectorAll("img")).map(carregarImagem));
    ajustarTextos(alvo);
    return paginas;
  }
  function pagina(doc, design, p, o) {
    const el = doc.createElement("div");
    el.className = "nx-cert-pagina";
    el.dataset["pagina"] = p.id;
    el.style.width = `${design.pagina.largura}mm`;
    el.style.height = `${design.pagina.altura}mm`;
    const fundo = desenharFundo(doc, p.fundo, o);
    if (fundo) {
      el.appendChild(fundo);
    }
    for (const e of p.elementos) {
      if (!e.oculto) {
        el.appendChild(elemento(doc, e, o));
      }
    }
    return el;
  }
  function desenharFundo(doc, f, o) {
    if (!f) {
      return null;
    }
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
        const img = doc.createElement("img");
        img.src = o.recurso(f.arquivo);
        img.alt = "";
        img.style.width = "100%";
        img.style.height = "100%";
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
        {
          const img = doc.createElement("img");
          img.src = o.recurso(f.previa ?? f.arquivo);
          img.alt = "";
          img.style.width = "100%";
          img.style.height = "100%";
          el.appendChild(img);
        }
        break;
    }
    return el;
  }
  function elemento(doc, e, o) {
    const el = doc.createElement("div");
    el.className = `nx-cert-el nx-cert-${e.tipo}`;
    el.dataset["elemento"] = e.id;
    el.style.left = `${e.x}mm`;
    el.style.top = `${e.y}mm`;
    el.style.width = `${e.largura}mm`;
    el.style.height = `${e.altura}mm`;
    if (e.rotacao) {
      el.style.transform = `rotate(${e.rotacao}deg)`;
    }
    if (e.opacidade != null && e.opacidade < 1) {
      el.style.opacity = String(e.opacidade);
    }
    switch (e.tipo) {
      case "texto":
        texto(doc, el, e.props);
        break;
      case "imagem": {
        const img = doc.createElement("img");
        img.src = o.recurso(e.props.arquivo);
        img.alt = "";
        img.style.objectFit = e.props.ajuste === "cobrir" ? "cover" : "contain";
        if (e.props.raio) {
          img.style.borderRadius = `${e.props.raio}mm`;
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
          el.style.borderRadius = p.forma === "elipse" ? "50%" : `${p.raio ?? 0}mm`;
        }
        break;
      }
      case "qrcode": {
        if (e.props.imagem) {
          const img = doc.createElement("img");
          img.src = e.props.imagem.startsWith("data:image/") ? e.props.imagem : o.recurso(e.props.imagem);
          img.alt = "QR code de valida\xE7\xE3o";
          el.appendChild(img);
        } else {
          el.style.border = "0.4mm dashed #94a3b8";
        }
        break;
      }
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
  function texto(doc, el, p) {
    el.style.justifyContent = VERTICAL[p.vertical ?? "topo"] ?? "flex-start";
    const t = doc.createElement("div");
    t.textContent = p.texto ?? "";
    t.style.fontFamily = familiaCss(p.fonte);
    t.style.fontSize = `${p.tamanho}pt`;
    t.style.fontWeight = String(p.peso ?? 400);
    t.style.fontStyle = p.italico ? "italic" : "normal";
    t.style.color = cor(p.cor, "#111827");
    t.style.textAlign = ALINHAMENTO[p.alinhamento ?? "esquerda"] ?? "left";
    t.style.lineHeight = String(p.entrelinha ?? 1.25);
    t.style.whiteSpace = p.quebrar === false ? "pre" : "pre-wrap";
    if (p.espacamento) {
      t.style.letterSpacing = `${p.espacamento}em`;
    }
    if (p.espacoPalavras) {
      t.style.wordSpacing = `${Number(p.espacoPalavras)}em`;
    }
    if (p.maiusculas) {
      t.style.textTransform = "uppercase";
    }
    if (p.ajuste === "reduzir") {
      el.dataset["ajuste"] = "reduzir";
      el.dataset["tamanho"] = String(p.tamanho);
      el.dataset["minimo"] = String(
        Math.min(p.tamanhoMinimo ?? Math.max(6, p.tamanho * 0.4), p.tamanho)
      );
    }
    el.appendChild(t);
  }
  function carregarImagem(img) {
    if (typeof img.decode === "function") {
      return img.decode().catch(() => void 0);
    }
    return Promise.resolve();
  }
  async function carregarFontes(doc, design) {
    const fontes = doc.fonts;
    if (!fontes?.load) {
      return;
    }
    const pedidos = /* @__PURE__ */ new Set();
    for (const p of design.paginas) {
      for (const e of p.elementos) {
        if (e.tipo === "texto" && !e.oculto) {
          const familia = familiaCss(e.props.fonte).split(",")[0];
          pedidos.add(
            `${e.props.italico ? "italic" : "normal"} ${e.props.peso ?? 400} 16px ${familia}`
          );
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
    for (const caixa of Array.from(raiz.querySelectorAll('[data-ajuste="reduzir"]'))) {
      const t = caixa.firstElementChild;
      if (!t) {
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
    }
  }

  // src/app/features/certificados/render/entrada-chromium.ts
  var ORIGEM = "https://nexordem.local";
  async function renderizar(json) {
    const design = JSON.parse(json);
    const raiz = document.getElementById("raiz");
    const paginas = await renderizarCertificado(design, raiz, {
      urlFontes: `${ORIGEM}/fontes`,
      recurso: (ref) => `${ORIGEM}/recursos/${encodeURIComponent(ref)}`,
      modo: "pdf"
    });
    return paginas.length;
  }
  globalThis.NexCertificado = { renderizar };
})();

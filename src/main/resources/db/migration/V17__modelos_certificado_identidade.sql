-- Modelos padrao de certificado com a identidade visual nova (navy + teal, Inter) e o logotipo da unidade.
-- So troca o modelo que ainda esta exatamente como veio no V13: se o super administrador ja editou, fica como esta.
-- Certificados ja emitidos nao mudam (o PDF ja foi gerado e guardado); vale para as proximas emissoes.

UPDATE modelo_certificado SET html_conteudo = $$
<div class="folha">
  <div class="moldura"><div class="filete">
    <div class="logo-topo">{{unidade.logo}}</div>
    <p class="unidade">{{unidade.descricao}}</p>
    <h1>Certificado</h1>
    <p class="intro">Certificamos que</p>
    <p class="nome">{{participante.nome}}</p>
    <p class="texto">{{certificado.texto}}</p>
    <p class="data">{{unidade.cidade}}, {{certificado.dataEmissao}}.</p>
    {{assinaturas}}
  </div></div>
  <div class="apoio">{{evento.parceiros}}</div>
  <div class="validacao">{{certificado.qrcode}}<p>Valide em {{certificado.urlValidacao}}<br/>Código {{certificado.codigo}}</p></div>
</div>
$$, css_conteudo = $$
body { margin: 0; font-family: Inter, sans-serif; color: #111827; }
.folha { width: 297mm; height: 210mm; position: relative; background: #ffffff; }
.moldura { position: absolute; top: 8mm; left: 8mm; width: 281mm; height: 194mm; box-sizing: border-box; border: 2mm solid #0b1b3f; }
.filete { margin: 2mm; width: 273mm; height: 186mm; box-sizing: border-box; border: 0.4mm solid #12a594;
  text-align: center; padding: 10mm 26mm 0 26mm; }
.logo-topo { height: 20mm; }
.logo-topo img.logo { max-height: 18mm; max-width: 80mm; }
.unidade { font-size: 9pt; font-weight: 600; letter-spacing: 2.5pt; text-transform: uppercase; color: #0e7c70; margin: 2mm 0 0; }
h1 { font-size: 34pt; font-weight: 700; letter-spacing: 7pt; text-transform: uppercase; color: #0b1b3f; margin: 3mm 0 1mm; }
.intro { font-size: 12.5pt; color: #5b6475; margin: 2mm 0 0; }
.nome { font-size: 25pt; font-weight: 700; color: #0b1b3f; margin: 2mm 0 4mm; }
.texto { font-size: 12.5pt; line-height: 1.5; margin: 0 6mm 4mm; color: #111827; }
.data { font-size: 11pt; color: #5b6475; margin: 0 0 3mm; }
.assinaturas { width: 100%; border-collapse: collapse; margin-top: 1mm; }
.assinaturas td { text-align: center; vertical-align: bottom; padding: 0 8mm; height: 22mm; font-size: 10pt; }
.assinaturas img { max-height: 14mm; max-width: 55mm; }
.assinaturas .linha { border-top: 0.3mm solid #0b1b3f; padding-top: 1.5mm; }
.assinaturas .cargo { font-size: 8.5pt; color: #5b6475; }
.apoio { position: absolute; left: 20mm; bottom: 15mm; width: 170mm; text-align: left; }
.apoio .parceiros img.logo { max-height: 11mm; max-width: 32mm; margin: 0 4mm 0 0; }
.validacao { position: absolute; right: 16mm; bottom: 15mm; width: 70mm; text-align: right; font-size: 6.5pt; color: #5b6475; }
.validacao img { width: 18mm; height: 18mm; }
.validacao p { margin: 1mm 0 0; }
.verso { padding: 18mm 22mm; font-size: 10.5pt; color: #111827; }
.verso h2 { color: #0b1b3f; font-size: 18pt; font-weight: 700; margin: 0 0 2mm; }
.verso .sub { color: #5b6475; margin: 0 0 6mm; }
.programacao { width: 100%; border-collapse: collapse; }
.programacao th { text-align: left; background: #e7f6f4; color: #0b1b3f; font-weight: 600; padding: 2mm 3mm; font-size: 9pt; }
.programacao td { padding: 2mm 3mm; border-bottom: 0.2mm solid #d6dce6; font-size: 9.5pt; vertical-align: top; }
.verso .rodape { margin-top: 8mm; font-size: 8pt; color: #5b6475; }
$$, atualizado_em = now()
WHERE nome = 'Clássico' AND padrao AND unidade_id IS NULL
  AND md5(html_conteudo) = 'bad0b9402ef77fe406607ffa9d8c5bb6' AND md5(css_conteudo) = 'fce34323d5432d721d02f68faf87e2c6';

UPDATE modelo_certificado SET html_conteudo = $$
<div class="folha">
  <div class="faixa">
    <div class="logo-faixa">{{unidade.logoFundoEscuro}}</div>
    <p class="unidade">{{unidade.descricao}}</p>
    <p class="titulo">Certificado</p>
    <div class="qr">{{certificado.qrcode}}<p>Código {{certificado.codigo}}</p></div>
  </div>
  <div class="conteudo">
    <p class="intro">Certificamos que</p>
    <p class="nome">{{participante.nome}}</p>
    <p class="texto">{{certificado.texto}}</p>
    <p class="data">{{unidade.cidade}}, {{certificado.dataEmissao}}.</p>
    {{assinaturas}}
    <p class="url">Autenticidade: {{certificado.urlValidacao}}</p>
  </div>
  <div class="apoio">{{evento.parceiros}}</div>
</div>
$$, css_conteudo = $$
body { margin: 0; font-family: Inter, sans-serif; color: #111827; }
.folha { width: 297mm; height: 210mm; position: relative; background: #ffffff; }
.faixa { position: absolute; left: 0; top: 0; width: 80mm; height: 210mm; box-sizing: border-box; background: #0b1b3f; color: #ffffff; padding: 16mm 10mm 0 12mm; border-right: 2mm solid #12a594; }
.logo-faixa { height: 24mm; }
.logo-faixa img.logo { max-width: 56mm; max-height: 20mm; }
.faixa .unidade { font-size: 8.5pt; font-weight: 600; letter-spacing: 1.5pt; text-transform: uppercase; margin: 8mm 0 0; color: #3dd6c3; }
.faixa .titulo { font-size: 26pt; font-weight: 700; line-height: 1.05; margin: 5mm 0 0; }
.faixa .qr { position: absolute; left: 12mm; bottom: 16mm; font-size: 7pt; color: #c9d2e3; }
.faixa .qr img { width: 24mm; height: 24mm; border: 1.5mm solid #ffffff; }
.faixa .qr p { margin: 1.5mm 0 0; }
.conteudo { position: absolute; left: 96mm; width: 183mm; top: 34mm; }
.intro { font-size: 11pt; font-weight: 600; color: #0e7c70; text-transform: uppercase; letter-spacing: 2pt; margin: 0; }
.nome { font-size: 28pt; font-weight: 700; margin: 3mm 0 6mm; color: #0b1b3f; }
.texto { font-size: 12.5pt; line-height: 1.55; margin: 0 0 6mm; color: #111827; }
.data { font-size: 10.5pt; color: #5b6475; margin: 0 0 8mm; }
.assinaturas { width: 100%; border-collapse: collapse; }
.assinaturas td { text-align: left; vertical-align: bottom; padding: 0 10mm 0 0; height: 22mm; font-size: 10pt; }
.assinaturas img { max-height: 14mm; max-width: 55mm; }
.assinaturas .linha { border-top: 0.3mm solid #12a594; padding-top: 1.5mm; }
.assinaturas .cargo { font-size: 8.5pt; color: #5b6475; }
.url { font-size: 7pt; color: #5b6475; margin: 6mm 0 0; }
.apoio { position: absolute; left: 96mm; bottom: 12mm; width: 183mm; }
.apoio .parceiros img.logo { max-height: 11mm; max-width: 32mm; margin: 0 5mm 0 0; }
.verso { padding: 18mm 22mm; font-size: 10.5pt; }
.verso h2 { color: #0b1b3f; font-size: 18pt; font-weight: 700; margin: 0 0 2mm; }
.verso .sub { color: #5b6475; margin: 0 0 6mm; }
.programacao { width: 100%; border-collapse: collapse; }
.programacao th { text-align: left; background: #e7f6f4; color: #0b1b3f; font-weight: 600; padding: 2mm 3mm; font-size: 9pt; }
.programacao td { padding: 2mm 3mm; border-bottom: 0.2mm solid #d6dce6; font-size: 9.5pt; vertical-align: top; }
.verso .rodape { margin-top: 8mm; font-size: 8pt; color: #5b6475; }
$$, atualizado_em = now()
WHERE nome = 'Moderno' AND padrao AND unidade_id IS NULL
  AND md5(html_conteudo) = '0553ca9b42ac2896ef0a9e1f59d26bff' AND md5(css_conteudo) = 'e9f7170d9b1241a30de643eb84f76a78';

UPDATE modelo_certificado SET html_conteudo = $$
<div class="folha">
  <div class="topo">
    <div class="logo-topo">{{unidade.logo}}</div>
    <p>{{unidade.descricao}}</p>
  </div>
  <div class="conteudo">
    <h1>Certificado</h1>
    <p class="intro">A {{unidade.descricao}} certifica que</p>
    <p class="nome">{{participante.nome}}</p>
    <p class="texto">{{certificado.texto}}</p>
    <p class="data">{{unidade.cidade}}, {{certificado.dataEmissao}}.</p>
    {{assinaturas}}
  </div>
  <div class="base">
    <div class="qr">{{certificado.qrcode}}</div>
    <p>Para conferir a autenticidade, acesse {{certificado.urlValidacao}} ou leia o QR code. Código {{certificado.codigo}}.</p>
    <div class="apoio">{{evento.parceiros}}</div>
  </div>
</div>
$$, css_conteudo = $$
body { margin: 0; font-family: Inter, sans-serif; color: #111827; }
.folha { width: 297mm; height: 210mm; position: relative; background: #ffffff; }
.topo { position: absolute; top: 0; left: 0; width: 297mm; height: 30mm; box-sizing: border-box; border-bottom: 1.2mm solid #12a594; background: #ffffff; }
.logo-topo { position: absolute; left: 16mm; top: 6mm; height: 18mm; width: 90mm; }
.logo-topo img.logo { max-height: 18mm; max-width: 90mm; }
.topo p { position: absolute; right: 16mm; top: 12mm; width: 160mm; margin: 0; text-align: right; font-size: 9.5pt; font-weight: 600; letter-spacing: 2pt; text-transform: uppercase; color: #0b1b3f; }
.conteudo { position: absolute; top: 44mm; left: 28mm; width: 241mm; text-align: center; }
h1 { font-size: 32pt; font-weight: 700; color: #0b1b3f; letter-spacing: 6pt; text-transform: uppercase; margin: 0 0 4mm; }
.intro { font-size: 12pt; margin: 0; color: #5b6475; }
.nome { font-size: 26pt; font-weight: 700; color: #0b1b3f; margin: 3mm 0 5mm; }
.texto { font-size: 12.5pt; line-height: 1.5; margin: 0 0 5mm; }
.data { font-size: 11pt; color: #5b6475; margin: 0 0 5mm; }
.assinaturas { width: 100%; border-collapse: collapse; }
.assinaturas td { text-align: center; vertical-align: bottom; padding: 0 8mm; height: 22mm; font-size: 10pt; }
.assinaturas img { max-height: 14mm; max-width: 55mm; }
.assinaturas .linha { border-top: 0.3mm solid #0b1b3f; padding-top: 1.5mm; }
.assinaturas .cargo { font-size: 8.5pt; color: #5b6475; }
.base { position: absolute; left: 0; width: 297mm; top: 184mm; height: 26mm; box-sizing: border-box; background: #f4f7fb; border-top: 1.2mm solid #0b1b3f; }
.base .qr { position: absolute; left: 14mm; top: 3mm; }
.base .qr img { width: 19mm; height: 19mm; }
.base p { margin: 0; position: absolute; left: 40mm; width: 140mm; top: 9mm; font-size: 7.5pt; color: #5b6475; }
.base .apoio { position: absolute; right: 14mm; top: 5mm; width: 95mm; text-align: right; }
.base .apoio .parceiros img.logo { max-height: 12mm; max-width: 28mm; margin: 0 0 0 4mm; }
.verso { padding: 18mm 22mm; font-size: 10.5pt; }
.verso h2 { color: #0b1b3f; font-size: 18pt; font-weight: 700; margin: 0 0 2mm; }
.verso .sub { color: #5b6475; margin: 0 0 6mm; }
.programacao { width: 100%; border-collapse: collapse; }
.programacao th { text-align: left; background: #e7f6f4; color: #0b1b3f; font-weight: 600; padding: 2mm 3mm; font-size: 9pt; }
.programacao td { padding: 2mm 3mm; border-bottom: 0.2mm solid #d6dce6; font-size: 9.5pt; vertical-align: top; }
.verso .rodape { margin-top: 8mm; font-size: 8pt; color: #5b6475; }
$$, atualizado_em = now()
WHERE nome = 'Institucional' AND padrao AND unidade_id IS NULL
  AND md5(html_conteudo) = '42b51c2393717f9ed5adf9a233d6d24c' AND md5(css_conteudo) = 'd07567d3b4dd2a98f5d017b72cd9ec00';

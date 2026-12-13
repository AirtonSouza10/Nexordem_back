# Templates de e-mail e de certificado

Guia para quem mantém o sistema. Para o fluxo do evento (inscrição, emissão, reemissão), veja
[eventos.md](eventos.md). As rotas completas estão no Swagger.

## Variáveis

Há um registro único de variáveis (`variaveis/VariavelRegistry` + `CatalogoVariaveis`) com contextos (`EMAIL_EVENTO`,
`MAILING`, `CERTIFICADO`). O editor de e-mail e o de certificado pedem a lista a
`GET /api/v1/variaveis?contexto=...` e **recusam salvar** um template com variável desconhecida.

| Recurso | Exemplo |
|---|---|
| Variável | `{{participante.nome}}` |
| Valor padrão | `{{participante.primeiroNome \| "Prezado(a)"}}` |
| Data com formato | `{{evento.dataInicio \| data:"dd/MM/yyyy"}}` |
| Maiúsculas | `{{participante.nome \| maiusculas}}` |
| Horas | `{{certificado.cargaHoraria \| horas}}` |
| Data em ata (só datas) | `{{posse.data \| extenso}}` → "Aos dez dias do mês de dezembro do ano de dois mil e vinte e seis" |
| Trecho opcional | `{{#comissao.nome}}por meio da {{comissao.nome}}{{/comissao.nome}}` (e `{{^x}}` para "quando vazio") |
| Bloco "Exibir só se…" (editor) | classe `nx-se-evento__linkTransmissao` ou `nx-senao-...` no bloco |

As formatações são aplicadas da esquerda para a direita sobre o valor de origem (data ISO, minutos). Todo valor é
escapado, menos os HTML gerados pelo próprio sistema (`inscricao.qrcode`, `inscricao.orientacao`).

## E-mails dos eventos

### Onde ficam

Os e-mails usam o mesmo cadastro de templates do Mailing (`mailing_template`, `TemplateMailing`), com:

- `escopo`: `MAILING`, `EVENTO_TRANSACIONAL` ou `EVENTO_DIVULGACAO`;
- `finalidade` (para os transacionais): `INSCRICAO_RECEBIDA`, `PENDENTE_PAGAMENTO`, `CONFIRMACAO_INSCRICAO`,
  `PAGAMENTO_CONFIRMADO`, `LEMBRETE`, `LISTA_ESPERA`, `VAGA_LIBERADA`, `CANCELAMENTO_INSCRICAO`,
  `CANCELAMENTO_EVENTO`, `CERTIFICADO_DISPONIVEL`, `COMUNICADO_PARTICIPANTES`, `CONVITE_PALESTRANTE`;
- `evento_id` (cópia personalizada de um evento) e `padrao` (o padrão da unidade, ou do sistema, para a finalidade).

O liga/desliga e o template de cada finalidade no evento ficam em `evento_email_automatico`.

Cada salvamento gera uma versão (`mailing_template_versao`), que pode ser restaurada.

### Qual template vai (`email/ResolvedorTemplateEmail`)

1. O personalizado do evento.
2. O padrão da unidade organizadora.
3. O modelo antigo (`ModeloEmail`) criado pela própria unidade.
4. O padrão do sistema (templates de fábrica).
5. O modelo antigo do sistema.

Sem nenhum, o e-mail automático não sai (a aba mostra "Sem template: não é enviado").

### Aba "E-mails automáticos" do evento

Por finalidade: ligar/desligar, origem do template (Do evento / Da unidade / Do sistema), **Personalizar para este
evento** (cópia ligada ao evento, aberta no editor), **Voltar ao padrão**, prévia com uma inscrição real e envio de
teste. Rotas: `/api/v1/eventos/{id}/emails-automaticos/finalidades/...`.

### Editor

O editor do Mailing (GrapesJS + MJML) ganhou blocos de evento: cartão do evento, banner, QR code, orientação,
dados da inscrição, "Minha inscrição", página do evento, transmissão, agenda (.ics) e certificado. Os blocos
dinâmicos ficam como marcadores no HTML e o backend os preenche no envio. O painel "Exibir só se…" liga um bloco a
uma variável.

### Templates de fábrica

`resources/eventos/emails/`: duas linhas visuais ("Institucional" e "Moderno"), cada uma com as 12 finalidades e 3
templates de divulgação (programação, novidades e agradecimento). São carregados na subida
(`TemplatesEventoFabrica`) e atualizados quando o arquivo muda (hash da origem). O HTML compilado de cada um fica abaixo de 100 KB (teste).

### Modelos antigos (`ModeloEmail`)

`MigracaoModelosEmailService` copia cada modelo para `mailing_template` (idempotente pela coluna
`legado_modelo_id`; o modelo antigo ganha `migrado_em`). O modelo
visual reaproveita o JSON do GrapesJS; o simples vira um bloco HTML com o layout padrão em volta, para sair igual.
Relatório: `GET /api/v1/modelos-email/migracao` (simulação) e `POST` (executa). Nada é apagado.

## Certificados

### Três tipos de modelo

| Tipo | Onde | Como gera o PDF |
|---|---|---|
| **Editor visual** (novo) | `certificado_template` + `certificado_template_versao` | Chromium headless com a mesma função de render do editor |
| HTML (avançado/legado) | `modelo_certificado`, tipo `HTML` | OpenHTMLtoPDF, sem mudança |
| Imagem de fundo (legado) | `modelo_certificado`, tipo `IMAGEM_FUNDO` | PDFBox; convertido automaticamente para o editor visual (abaixo) |

### Formato do design (JSON v1)

Tudo em milímetros. Um template tem `pagina` (formato, orientação, largura, altura, sangria, margem de segurança) e
`paginas` (frente e, se quiser, verso). Cada página tem `fundo` (`cor`, `degrade`, `imagem` com ajuste
`cobrir`/`conter`, ou `pdf`, que entra por baixo como vetor) e `elementos`.

Elementos: `texto` (texto rico com variáveis, ajuste "reduzir para caber" com mínimo e máximo de linhas), `imagem`,
`forma` (retângulo, círculo, linha), `qrcode`, `assinatura`, `assinaturas` (todas as do evento), `logotipo`
(do cadastro da unidade e dos parceiros do evento), `moldura` (ornamentos SVG de fábrica, com a cor da paleta) e
`programacao` (tabela das sessões, para o verso). Todos têm `x`, `y`, `largura`, `altura`, `rotacao`, `opacidade`,
`travado`, `editavel` (modo conteúdo) e `regra` ("Exibir só se…"). O `texto` aceita `recuoPrimeiraLinha` (mm, de 0 a
50; vira `text-indent`), usado no texto de ata do termo de posse.

O validador (`ValidadorDesign`) recusa CSS com `url()`, fontes fora do catálogo, arquivos que não são do
armazenamento do sistema e SVG não limpo pelo `SanitizadorSvg`.

### Fontes

Embutidas (sem rede): Inter, Montserrat, Playfair Display, EB Garamond e Great Vibes, com acentos. A unidade pode
enviar fontes próprias (WOFF2/TTF/OTF, com aceite de licença) em `/api/v1/certificados/fontes`.

### Renderização

1. O backend resolve variáveis e regras e gera o JSON preenchido (`RenderDesignCertificado.resolver`).
2. `ChromiumCertificados` (Playwright Java) mantém navegadores abertos (`CHROMIUM_PAGINAS`, padrão 2). A página
   não acessa a rede: fontes e arquivos vêm por rotas internas.
3. A mesma função de render do editor (`render-certificado.ts` no front) é empacotada em
   `resources/certificados/render/render-certificado.js` por `node scripts/gerar-render-certificado.mjs`.
   `--verificar` falha se o pacote estiver velho. Não edite o `.js` à mão.
4. Fundo em PDF: o PDFBox sobrepõe o resultado ao PDF original, que continua vetorial.

**Fidelidade**: `FidelidadePreviaPdfTest` compara a página como aparece na tela (o mesmo desenho do editor) com o
PDF rasterizado, para cada modelo de fábrica, com nome comum e com nome longo. Hoje todos ficam entre 99,7% e
99,9% iguais (o resto é a suavização das bordas). As imagens de diferença ficam em `target/fidelidade-certificado`.

### Galeria e versões

`/modelos-certificado` mostra os templates do sistema, da unidade e (no evento) as cópias do evento, com miniatura.
Cada salvamento é uma versão imutável; dá para ver e restaurar versões, duplicar, ativar, desativar e arquivar.
Modos de edição: `LIVRE` (layout à vontade) e `CONTEUDO` (quem configura o evento só troca os textos marcados).
Sete modelos de fábrica: Clássico, Moderno, Institucional, Minimalista, Moldura dourada, Retrato (palestrante) e
Termo de posse. Categorias (filtro da galeria): participação, palestrante, organização, outro e **termo de posse**
(`POSSE`).

### Termo de posse

Modelo de fábrica `termo-posse` (A4 em pé, categoria `POSSE`), feito a partir do termo da OAB/DF: borda fina,
logotipo da unidade, cabeçalho em três linhas (a terceira é `{{unidade.descricao | maiusculas}}`), título, texto de
ata justificado com recuo de 12,7 mm, a assinatura nº 1 do evento (presidente) e a linha do empossado(a). Fontes:
Inter no cabeçalho e EB Garamond no resto (o sistema não tem Arial, Times nem Cambria). Todos os textos são
editáveis no modo conteúdo (para outra seccional, troque "OAB/DF" e "Conselho Seccional..." no texto). O QR code e o
texto de validação vêm **ocultos**: reexiba as duas camadas no editor para imprimi-los.

Variáveis da posse (contexto `CERTIFICADO`):

| Variável | Valor |
|---|---|
| `posse.data` | data de início do evento (use `\| extenso` para o texto de ata) |
| `posse.comissao` | comissão em que a pessoa toma posse (um termo por comissão) |
| `posse.cargo` | cargo da pessoa nessa comissão ("membro(a)", "presidente"...), vazio sem vínculo aprovado |
| `posse.mandato` | campo "Mandato / período da posse" do evento; vazio = "para o ano de {ano da posse}" |

No e-mail do certificado, `{{certificado.documento}}` vale "certificado" ou "termo de posse" (os dois templates de
fábrica de "certificado disponível" usam a variável no assunto, no título e no texto).

### Modelo por tipo no evento

A configuração do certificado do evento tem um template por tipo (participante, palestrante, organização). Ordem
usada na emissão (`CertificadoService.renderizar`):

1. o template do tipo;
2. o modelo antigo do tipo;
3. o template dos participantes;
4. o modelo antigo dos participantes;
5. o primeiro modelo antigo ativo da unidade.

**Personalizar para este evento** (`POST /api/v1/eventos/{id}/certificados/personalizacao/{tipo}`) copia o template
do tipo para uma cópia ligada ao evento (nome "Origem · Evento"), aberta no mesmo editor, por exemplo para pôr o
banner ou os parceiros daquele evento. **Voltar ao modelo da unidade** (`DELETE` na mesma rota) volta para o de
origem e arquiva a cópia se ninguém mais a usa.

Certificados já emitidos não mudam. Cada certificado guarda a versão do template usada (`template_versao_id`), e uma
reemissão usa o modelo escolhido no momento.

### Emissão em lote

`EmissaoCertificadosWorker` gera em paralelo (`CERTIFICADO_EMISSAO_PARALELO`, padrão 3) e atualiza o progresso a
cada 5. `EmissorDesignCertificado` guarda em cache, durante o lote, os arquivos (fundos, logotipos, assinaturas, até
48 de 8 MB) e os designs por versão. Medição com 300 certificados (máquina de desenvolvimento):

| Modelo | Antes (um por vez) | Agora (3 em paralelo) |
|---|---|---|
| HTML antigo | 17,0 s | 7,5 s |
| Imagem de fundo antiga | 7,8 s | 2,7 s |
| Clássico do editor visual | 7,5 s | 4,0 s |
| Imagem de fundo convertida | 14,7 s | 7,1 s |

### Conversão dos modelos com imagem de fundo

Na subida, `MigracaoModelosCertificadoService` converte cada modelo `IMAGEM_FUNDO` que ainda não tem template
(`ConversorModeloFundo`, função pura):

- o fundo vira o mesmo arquivo (imagem com ajuste "cobrir" ou PDF);
- cada campo em % vira um elemento em mm na mesma posição;
- SERIF → EB Garamond, SANS → Inter e MONO → Inter (com aviso);
- o verso HTML vira uma página com a programação (com aviso).

Depois gera o PDF antigo e o novo com dados de exemplo e compara (similaridade abaixo de 90% gera aviso). O modelo
antigo continua igual e funcionando. O evento só passa a usar o convertido quando alguém escolhe: a aba
Certificados avisa "Este modelo já tem uma versão no editor visual" com o botão **Usar**. Relatório: `GET /api/v1/certificados/templates/migracao` e o painel
"Modelos antigos" em `/modelos-certificado`.

## Segurança e auditoria

- HTML de e-mail passa pelo `SanitizadorHtmlEmail`; textos do certificado pela limpeza do jsoup; SVG pelo
  `SanitizadorSvg`. Imagens e fontes só do armazenamento do sistema.
- Toda rota confere a permissão no backend (`EscopoUnidadeService`, `EventoAcessoService`): templates do sistema só
  pelo SUPER_ADMIN; da unidade, pela gestão da unidade; do evento, pela organização do evento.
- Auditoria em criar, alterar, restaurar versão, duplicar, personalizar para evento, voltar ao modelo, ativar,
  desativar, arquivar e na conversão automática.

## Acessibilidade

- axe-core (WCAG 2.1 AA) sem violações nas telas novas, em 1440 px e 390 px: galerias de e-mail e de certificado,
  abas E-mails e Certificados do evento, editores e diálogos de escolha e de prévia.
- Editor de certificado por teclado: Tab percorre os elementos da página (os travados ficam na lista de
  camadas), setas movem 1 mm (Shift 10 mm, Alt 0,1 mm), Delete exclui, Ctrl+Z/Ctrl+Y desfazem e refazem,
  Ctrl+C/V/D copiam, colam e duplicam, Ctrl+↑/↓ mudam a camada e Ctrl+S salva. O painel de propriedades tem campos
  para posição, tamanho e rotação. A lista completa está no botão de atalhos.

## Testes

- Backend (unitários, rodam sem Docker): `MotorVariaveisTest`, `VariavelRegistryTest`,
  `ResolvedorTemplateEmailTest`, `CondicoesTest`, `TemplatesEventoFabricaTest`, `AgendaIcsTest`,
  `MigracaoModelosEmailServiceTest`, `CampanhaVisualTest`, `RenderDesignCertificadoTest`,
  `TemplatesCertificadoFabricaTest`, `ConversorModeloFundoTest`, `FidelidadePreviaPdfTest` e
  `BenchCertificadosTest` (medição). Os que usam Chromium pulam se a máquina não tiver.
- Integração (Testcontainers, precisam de Docker): rotas novas com permissão.
- Front: specs do editor de certificado (desfazer, camadas, alinhar), dos blocos de evento, da galeria e da aba
  Certificados (`npx ng test`).

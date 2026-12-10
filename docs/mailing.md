# Módulo de mailing

Guia para quem instala e mantém o sistema. As rotas completas estão no Swagger (tags "Mailing - ..." e
"Público - mailing").

## Visão geral

1. Contatos ficam em categorias (listas) por unidade. Entram à mão, por planilha, pelos participantes de
   eventos ou pelo formulário público de inscrição (com confirmação por e-mail).
2. Campanhas são montadas no editor visual (MJML), a partir de um template ou do zero, e vão para categorias,
   contatos escolhidos ou uma pessoa.
3. O disparo respeita os limites por minuto e por hora da unidade (Configurações do mailing) e a lista de
   supressão (descadastros, bounces, reclamações e bloqueios manuais).
4. Cada mensagem leva o link de descadastro, o cabeçalho `List-Unsubscribe` com descadastro em um clique
   (RFC 8058), um `Message-ID` próprio e, se ligado na campanha, o pixel de abertura e os links rastreados.
5. Relatórios: por campanha, visão geral da unidade, calendário e histórico por contato.

## Variáveis de ambiente

| Variável | Para quê |
|---|---|
| `API_URL` (`api.publica.url`) | Endereço **público** da API. Vai dentro dos e-mails: imagens, pixel de abertura, links rastreados e descadastro em um clique. Se apontar para `localhost` ou para uma rede interna, as imagens não aparecem, aberturas e cliques não são contados e o descadastro pelo Gmail/Outlook falha. Use HTTPS. |
| `FRONT_URL` (`api.front.url`) | Endereço público do front: páginas de descadastro, preferências, versão web, confirmação de remetente e de inscrição. |
| `API_MAILING_RETORNOS_SEGREDO` (`api.mailing.retornos.segredo`) | Segredo do webhook de bounces e reclamações. Sem ele o webhook responde 404 (fica desligado). Gere um valor longo e aleatório (por exemplo `openssl rand -hex 32`) e configure o mesmo valor no provedor. Nunca coloque no repositório. |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_STARTTLS` | Servidor SMTP (o mesmo dos e-mails de eventos). |
| `MAIL_FROM` | Remetente padrão. As campanhas usam o remetente verificado da unidade quando há um. |
| `EMAIL_ENVIO_HABILITADO` | `false` deixa tudo na fila sem sair (homologação). |
| `EMAIL_LIMITE_POR_MINUTO` | Teto global da fila de e-mails, acima dos limites de cada unidade. |
| `TURNSTILE_SECRET`, `TURNSTILE_SITE_KEY` | Captcha (Cloudflare Turnstile) do formulário público de inscrição, o mesmo da inscrição em eventos. Sem eles o captcha fica desligado. |

No Windows (PowerShell), para testar localmente:

```powershell
$env:API_URL = "https://api.suaentidade.org.br"
$env:API_MAILING_RETORNOS_SEGREDO = "cole-aqui-o-valor-gerado"
```

## Domínio do remetente: SPF, DKIM e DMARC

Sem os três, Gmail, Outlook e Yahoo tendem a mandar as campanhas para o spam ou recusá-las. Desde 2024,
Gmail e Yahoo **exigem** SPF, DKIM e DMARC de quem envia mais de 5.000 mensagens por dia para eles, além do
descadastro em um clique (o sistema já manda o cabeçalho). Configure no DNS do domínio usado nos remetentes
(por exemplo `ceilandia.oab.org.br`):

### SPF

Um único registro TXT na raiz do domínio, listando quem pode enviar em nome dele:

```
seudominio.org.br.  TXT  "v=spf1 include:_spf.provedor.com ~all"
```

- Troque `include:` pelo valor que o seu provedor SMTP informa (Google Workspace: `include:_spf.google.com`;
  Amazon SES: `include:amazonses.com`; Brevo: `include:spf.brevo.com`; servidor próprio: `ip4:x.x.x.x`).
- Só pode haver **um** registro `v=spf1` por domínio; junte os `include:` num só.
- Limite de 10 consultas DNS no total (cada `include` conta).

### DKIM

O provedor gera um par de chaves e informa um ou mais registros (TXT ou CNAME) do tipo
`seletor._domainkey.seudominio.org.br`. Publique exatamente como ele mandou e ative a assinatura no painel do
provedor. Use chave de 2048 bits quando houver a opção.

### DMARC

Registro TXT em `_dmarc.seudominio.org.br`:

```
_dmarc.seudominio.org.br.  TXT  "v=DMARC1; p=none; rua=mailto:dmarc@seudominio.org.br; adkim=r; aspf=r"
```

- Comece com `p=none` e acompanhe os relatórios (`rua`) por algumas semanas.
- Quando todo e-mail legítimo passar (SPF ou DKIM **alinhado** com o domínio do `From`), suba para
  `p=quarantine` e depois `p=reject`.
- O domínio do remetente das campanhas precisa ser o mesmo (ou subdomínio) do domínio assinado no DKIM:
  é isso que o "alinhamento" verifica.

### Conferindo

- Mande uma campanha de teste para uma conta Gmail e abra "Mostrar original": SPF, DKIM e DMARC devem
  aparecer como `PASS`.
- Ferramentas úteis: Google Postmaster Tools (reputação e taxa de spam no Gmail), mail-tester.com,
  MXToolbox (consulta de SPF/DKIM/DMARC).

### Remetentes verificados

Em Configurações do mailing, o administrador cadastra os endereços que podem aparecer como remetente das
campanhas de cada unidade. O sistema manda um link para o endereço; só depois do clique ele aparece no
assistente da campanha. Isso não substitui o SPF/DKIM: o domínio do endereço precisa autorizar o servidor SMTP.

## Limites dos provedores SMTP

Os números mudam; confira sempre a página do provedor. Valores de referência no fim de 2026:

| Provedor | Limite típico | Observação |
|---|---|---|
| Gmail gratuito | cerca de 500 destinatários por dia | não serve para campanhas |
| Google Workspace | cerca de 2.000 mensagens por dia por usuário | pensado para e-mail pessoal; volume alto derruba a conta por algumas horas |
| Amazon SES | começa no "sandbox" (200 por dia, 1 por segundo, só para endereços verificados); depois o limite é o liberado para a conta | pedir saída do sandbox no console |
| Brevo, SendGrid, Mailgun, Postmark e similares | conforme o plano | todos têm webhook de bounce e reclamação |

Ajuste "Limite por minuto" e "Limite por hora" de cada unidade (Configurações do mailing) para ficar **abaixo**
do limite do provedor, lembrando que os e-mails de eventos saem pela mesma fila. Ao trocar de provedor ou de
domínio, aqueça a reputação: comece com poucas centenas por dia, para os contatos mais engajados, e aumente aos
poucos ao longo de 2 a 4 semanas.

## Bounces e reclamações (webhook)

`POST {API_URL}/api/v1/publico/mailing/retornos`, cabeçalho `X-Nexordem-Segredo: <API_MAILING_RETORNOS_SEGREDO>`,
corpo JSON com uma lista:

```json
[
  { "tipo": "BOUNCE_PERMANENTE", "email": "fulano@exemplo.com", "token": null, "detalhe": "550 mailbox unavailable" },
  { "tipo": "RECLAMACAO", "email": "ciclano@exemplo.com", "token": "token-do-destinatario", "detalhe": null }
]
```

- `tipo`: `BOUNCE_PERMANENTE`, `BOUNCE_TEMPORARIO` (só registrado, não bloqueia) ou `RECLAMACAO`.
- `token`: opcional. É o token do destinatário que vai no `Message-ID` (`mailing.<campanha>.<envio>.<token>@...`)
  e nos links. Com ele, o retorno vale só para a unidade da campanha; sem ele, para todas em que o e-mail é contato.
- Bounce permanente e reclamação colocam o e-mail na supressão da unidade e mudam o contato para BOUNCE ou
  DESCADASTRADO.
- A maioria dos provedores manda o próprio formato; use um pequeno adaptador (função serverless, por exemplo)
  que traduza para este JSON, ou peça a quem mantém o sistema para incluir o formato nativo.

## Rastreamento de aberturas e cliques

- Ligado por campanha, no passo 1 do assistente. Aberturas usam um pixel 1x1; cliques passam por
  `/api/v1/publico/mailing/r/{token}/{link}`, que só redireciona para links da própria campanha (sem open redirect).
- Aberturas são aproximadas: muitos programas bloqueiam imagens, e alguns (Apple Mail Privacy Protection)
  abrem todas automaticamente. Um clique também conta como abertura.
- LGPD: o rastreamento é tratamento de dado pessoal. Use só com base legal adequada (consentimento ou legítimo
  interesse documentado) e avise na política de privacidade.
- "Reenviar para quem não abriu" (no acompanhamento da campanha concluída) cria um rascunho com o mesmo
  conteúdo, só para quem recebeu e não abriu nem clicou. Troque o assunto e não reenvie mais de uma vez.

## Formulário público de inscrição na lista

- Configurado em Configurações do mailing (gestão da unidade): título, texto, categoria de entrada e se a pessoa
  pode escolher a categoria. Endereço público: `{FRONT_URL}/m/inscricao/{unidadeId}`.
- Dupla confirmação: a pessoa preenche (com captcha e o aceite), recebe um link válido por 7 dias e só vira
  contato depois do clique (origem FORMULÁRIO, base legal CONSENTIMENTO, data do consentimento e IP na auditoria).
- A resposta é sempre a mesma, esteja o e-mail na lista ou não; pedidos repetidos do mesmo e-mail em menos de
  10 minutos não geram outro link.
- Quem tinha se descadastrado volta à lista com o novo consentimento; bounces e bloqueios manuais continuam valendo.

## Integração com eventos

- **Divulgar evento**: na página do evento (publicado e público), o botão cria uma campanha em rascunho com o
  template "Convite para evento" já preenchido (título, data, local, resumo, banner e link da página pública).
  Revise, escolha os destinatários e envie.
- **E-mails dos eventos no editor visual**: em Modelos de e-mail, "Abrir no editor visual" monta o e-mail com
  os blocos do mailing e as variáveis dos eventos. O texto simples fica guardado e "Voltar ao modelo simples"
  o restaura. Modelos que nunca passaram pelo editor continuam iguais. Como são e-mails da inscrição (e não de
  uma lista), o rodapé de descadastro vira um aviso de que a mensagem decorre da inscrição.

## Boas práticas de entregabilidade

- Mande só para quem pediu ou tem relação clara com a entidade; nunca compre ou importe listas de terceiros.
- Mantenha a taxa de reclamação (spam) abaixo de 0,1% e nunca acima de 0,3% (limite do Gmail).
- Remova quem não abre há muitos meses (filtro "não abriu" nos relatórios) e respeite a supressão: o sistema
  já ignora descadastrados, bounces e reclamações.
- Assunto claro, sem caixa-alta ou excesso de pontuação; pré-cabeçalho preenchido; equilíbrio entre texto e
  imagens; sempre um texto alternativo nas imagens (o verificador do editor avisa) e HTML abaixo de ~100 KB
  (o Gmail corta acima disso).
- Remetente reconhecível e estável (nome da subseção) e um "Responder para" que alguém lê.
- Envie em horários consistentes e evite picos: prefira agendar e deixar os limites por hora trabalharem.
- Teste antes: "Enviar teste" para contas Gmail e Outlook e a verificação de links do editor.

## LGPD

- Cada contato tem base legal (consentimento, legítimo interesse, execução de contrato etc.) e a data do
  consentimento quando houver.
- O titular pode sair da lista ou trocar de categoria pelo link do e-mail, sem login.
- Na ficha do contato, a gestão exporta os dados do titular e pode excluí-los (anonimizando o histórico de envios).
- Todas as ações ficam na auditoria.

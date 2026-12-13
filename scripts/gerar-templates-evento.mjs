// Gera os templates de fabrica dos e-mails dos eventos (src/main/resources/eventos/emails/*.mjml e templates.json)
// em duas linhas visuais: "institucional" e "moderno". Esta e a fonte: altere aqui e rode
//   node scripts/gerar-templates-evento.mjs && node scripts/compilar-templates-mailing.mjs
// (o segundo compila o MJML das duas pastas de templates de fabrica).
import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const dir = 'src/main/resources/eventos/emails';
mkdirSync(dir, { recursive: true });

const FONTE = "Inter, -apple-system, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif";
const NAVY = '#0b1b3f';
const TEAL = '#0e7c70';
const TEAL_CLARO = '#12a594';
const TEXTO = '#111827';
const SUAVE = '#5b6475';

const LINHAS = {
  institucional: {
    nome: 'Institucional',
    fundo: '#f4f6fa',
    cartao: '#ffffff',
    raio: '0px',
    botaoRaio: '8px',
    destaque: '#f8fafc',
    borda: '#e3e8f0',
  },
  moderno: {
    nome: 'Moderno',
    fundo: '#eaf4f3',
    cartao: '#ffffff',
    raio: '16px',
    botaoRaio: '999px',
    destaque: '#f0fdfa',
    borda: '#c9ece7',
  },
};

/** Texto editavel; attrs sobrepoe os padroes (font-size, color...). */
function t(conteudo, attrs = '') {
  const valores = { 'font-family': FONTE, 'font-size': '15px', 'line-height': '1.6', color: TEXTO };
  const extras = [];
  for (const m of attrs.matchAll(/([a-z-]+)="([^"]*)"/g)) {
    if (m[1] in valores) valores[m[1]] = m[2];
    else extras.push(`${m[1]}="${m[2]}"`);
  }
  const base = Object.entries(valores).map(([k, v]) => `${k}="${v}"`);
  return `<mj-text css-class="nx-editavel" ${[...base, ...extras].join(' ')}>${conteudo}</mj-text>`;
}

/** Secao do corpo (cartao branco). cond: "Exibir so se" (variavel que precisa ter valor). */
function secao(l, colunas, { padding = '0 16px', cond = null, fundo = null } = {}) {
  const classe = cond ? ` css-class="nx-se-${cond.replace(/\./g, '__')}"` : '';
  return `    <mj-section${classe} background-color="${fundo ?? LINHAS[l].cartao}" padding="${padding}">${colunas}</mj-section>`;
}
const col = (...itens) => `<mj-column>${itens.join('')}</mj-column>`;

function botao(l, texto, href, { secundario = false } = {}) {
  const L = LINHAS[l];
  return `<mj-button css-class="nx-editavel" font-family="${FONTE}" background-color="${secundario ? '#ffffff' : TEAL}" color="${secundario ? TEAL : '#ffffff'}" border="${secundario ? `1px solid ${TEAL}` : 'none'}" border-radius="${L.botaoRaio}" font-size="15px" font-weight="600" inner-padding="12px 24px" href="${href}" align="${l === 'moderno' ? 'center' : 'left'}" padding="6px 25px">${texto}</mj-button>`;
}

// ------------------------------ blocos ------------------------------

const B = {
  banner: (l) =>
    secao(l, col(`<mj-image src="{{evento.bannerUrl}}" alt="{{evento.titulo}}" padding="0 25px" border-radius="${l === 'moderno' ? '12px' : '0px'}"></mj-image>`), {
      padding: '0 16px 8px',
      cond: 'evento.bannerUrl',
    }),
  cartao: (l) => {
    const L = LINHAS[l];
    const rotulo = (r) =>
      `<span style="display:block;font-size:12px;font-weight:700;letter-spacing:1px;text-transform:uppercase;color:${TEAL};">${r}</span>`;
    return [
      secao(
        l,
        col(
          t(
            `${rotulo('Evento')}<strong style="color:${NAVY};font-size:16px;">{{evento.titulo}}</strong><br><br>` +
              `${rotulo('Quando')}{{evento.dataInicio}}, das {{evento.horaInicio}} às {{evento.horaFim}}<br><br>` +
              `${rotulo('Onde')}{{evento.local}}{{#evento.endereco}}<br>{{evento.endereco}}{{/evento.endereco}}`,
            ` container-background-color="${L.destaque}" padding="16px 20px"`,
          ),
        ),
        { padding: '8px 41px 0' },
      ),
      secao(
        l,
        col(
          t(
            `${rotulo('Transmissão')}<a href="{{evento.linkTransmissao}}" style="color:${TEAL};">Assistir on-line</a>`,
            ` container-background-color="${L.destaque}" padding="0 20px 16px"`,
          ),
        ),
        { padding: '0 41px', cond: 'evento.linkTransmissao' },
      ),
    ].join('\n');
  },
  qrcode: (l) =>
    secao(
      l,
      col(
        t(`{{inscricao.qrcode}}`, ' align="center" padding="16px 25px 4px"'),
        t(
          `Apresente este QR code na entrada.<br>Código da inscrição: <strong style="color:${NAVY};">{{inscricao.codigo}}</strong>`,
          ` align="center" font-size="13px" color="${SUAVE}" padding="0 25px 8px"`,
        ),
      ),
      { padding: '8px 16px 0', cond: 'inscricao.qrcode' },
    ),
  orientacao: (l) =>
    secao(l, col(t('{{inscricao.orientacao}}', ` container-background-color="${LINHAS[l].destaque}" padding="12px 20px"`)), {
      padding: '8px 41px 0',
      cond: 'inscricao.orientacao',
    }),
  dados: (l) =>
    secao(
      l,
      col(
        t(
          `<table role="presentation" cellpadding="0" cellspacing="0" width="100%" style="font-size:14px;">` +
            linhaDado('Código', '<strong>{{inscricao.codigo}}</strong>') +
            linhaDado('Situação', '{{inscricao.situacao}}') +
            linhaDado('Categoria', '{{inscricao.categoria}}') +
            linhaDado('Valor', '{{inscricao.valor}}') +
            `</table>`,
          ' padding="8px 25px"',
        ),
      ),
      { padding: '4px 16px 0' },
    ),
  motivo: (l) =>
    secao(l, col(t(`<strong style="color:${NAVY};">Motivo:</strong> {{inscricao.motivo}}`, ' padding="8px 25px"')), {
      padding: '0 16px',
      cond: 'inscricao.motivo',
    }),
  certificado: (l) =>
    secao(
      l,
      col(
        t(
          `Código de validação: <strong style="color:${NAVY};">{{certificado.codigo}}</strong><br>Qualquer pessoa pode conferir a autenticidade no link abaixo.`,
          ` container-background-color="${LINHAS[l].destaque}" padding="12px 20px"`,
        ),
      ),
      { padding: '8px 41px 0' },
    ),
  botoes: (l, ...lista) =>
    lista
      .map(([texto, href, opcoes = {}]) =>
        secao(l, col(botao(l, texto, href, opcoes)), { padding: '4px 16px 0', cond: opcoes.cond ?? null }),
      )
      .join('\n'),
  texto: (l, html) => secao(l, col(t(html, ' padding="8px 25px"')), { padding: '0 16px' }),
};

function linhaDado(rotulo, valor) {
  return `<tr><td style="padding:6px 0;border-bottom:1px solid #e3e8f0;color:${SUAVE};width:40%;">${rotulo}</td><td style="padding:6px 0;border-bottom:1px solid #e3e8f0;">${valor}</td></tr>`;
}

// ------------------------------ estrutura ------------------------------

function cabecalho(l, rotulo, titulo) {
  const L = LINHAS[l];
  if (l === 'institucional') {
    return [
      `    <mj-section padding="20px 0 0"><mj-column><mj-spacer height="4px" container-background-color="${TEAL_CLARO}"></mj-spacer></mj-column></mj-section>`,
      `    <mj-section background-color="#ffffff" padding="16px 16px 8px"><mj-column><mj-image css-class="nx-logo" src="{{unidade.logoUrl}}" alt="{{unidade.nome}}" width="150px" align="left" padding="8px 25px"></mj-image></mj-column></mj-section>`,
      `    <mj-section background-color="${NAVY}" padding="20px 16px"><mj-column>` +
        t(rotulo, ` font-size="12px" font-weight="700" letter-spacing="1px" text-transform="uppercase" color="#7ee0d3" padding="0 25px 4px"`) +
        t(titulo, ` font-size="24px" font-weight="700" line-height="1.3" color="#ffffff" padding="0 25px"`) +
        `</mj-column></mj-section>`,
    ].join('\n');
  }
  return [
    `    <mj-section padding="28px 0 12px"><mj-column><mj-image css-class="nx-logo" src="{{unidade.logoUrl}}" alt="{{unidade.nome}}" width="140px" align="center" padding="0 25px"></mj-image></mj-column></mj-section>`,
    `    <mj-section background-color="${L.cartao}" border-radius="${L.raio} ${L.raio} 0 0" padding="28px 16px 8px"><mj-column>` +
      t(
        `<span style="display:inline-block;padding:4px 12px;border-radius:999px;background:#ccfbf1;color:${TEAL};">${rotulo}</span>`,
        ` align="center" font-size="12px" font-weight="700" letter-spacing="0.5px" padding="0 25px 12px"`,
      ) +
      t(titulo, ` align="center" font-size="26px" font-weight="700" line-height="1.25" color="${NAVY}" padding="0 25px"`) +
      `</mj-column></mj-section>`,
  ].join('\n');
}

function rodape(l, divulgacao = false) {
  const L = LINHAS[l];
  const fecho =
    l === 'moderno'
      ? `    <mj-section background-color="${L.cartao}" border-radius="0 0 ${L.raio} ${L.raio}" padding="0 0 20px"><mj-column><mj-spacer height="4px"></mj-spacer></mj-column></mj-section>`
      : `    <mj-section background-color="${L.cartao}" padding="0 0 20px"><mj-column><mj-spacer height="4px"></mj-spacer></mj-column></mj-section>`;
  return `${fecho}
    <mj-section css-class="nx-rodape" background-color="${L.fundo}" padding="16px 0 28px">
      <mj-column>
        <mj-text align="center" font-family="${FONTE}" font-size="12px" line-height="1.6" color="${SUAVE}">
          <strong style="color:${NAVY};">{{unidade.nome}}</strong><br>
          ${
            divulgacao
              ? `Você recebeu este comunicado porque participa de um evento da {{unidade.nome}}.<br><a href="{{link.descadastro}}" style="color:${SUAVE};text-decoration:underline;">Não quero mais receber comunicados</a>`
              : 'Você recebeu este e-mail por causa da sua inscrição em um evento da {{unidade.nome}}.'
          }
        </mj-text>
      </mj-column>
    </mj-section>`;
}

function documento(l, rotulo, titulo, corpo, divulgacao = false) {
  const L = LINHAS[l];
  return `<mjml>
  <mj-head>
    <mj-attributes><mj-all font-family="${FONTE}"></mj-all></mj-attributes>
    <mj-style>a { color: ${TEAL}; }</mj-style>
  </mj-head>
  <mj-body width="600px" background-color="${L.fundo}">
${cabecalho(l, rotulo, titulo)}
${corpo.filter(Boolean).join('\n')}
${rodape(l, divulgacao)}
  </mj-body>
</mjml>
`;
}

// ------------------------------ finalidades ------------------------------

const OLA = 'Olá, {{participante.primeiroNome}}!';
const VER = ['Ver minha inscrição', '{{inscricao.linkConsulta}}'];
const PAGINA = ['Página do evento', '{{evento.link}}', { secundario: true }];
const AGENDA = ['Adicionar à agenda', '{{evento.linkAgenda}}', { secundario: true }];
const AO_VIVO = ['Assistir à transmissão', '{{evento.linkTransmissao}}', { cond: 'evento.linkTransmissao' }];

const FINALIDADES = [
  {
    finalidade: 'INSCRICAO_RECEBIDA',
    rotulo: 'Inscrição recebida',
    titulo: 'Recebemos sua inscrição',
    assunto: 'Recebemos sua inscrição: {{evento.titulo}}',
    preHeader: 'Falta pouco: veja o próximo passo para garantir sua vaga',
    descricao: 'Inscrição em análise, com o próximo passo e os dados da inscrição.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>Sua inscrição em <strong>{{evento.titulo}}</strong> chegou e está em análise. Veja abaixo o que falta.`),
      B.orientacao(l),
      B.dados(l),
      B.cartao(l),
      B.botoes(l, VER),
    ],
  },
  {
    finalidade: 'PENDENTE_PAGAMENTO',
    rotulo: 'Falta o pagamento',
    titulo: 'Sua vaga está reservada',
    assunto: 'Conclua o pagamento: {{evento.titulo}}',
    preHeader: 'Valor de {{inscricao.valor}}: veja como pagar e confirmar sua vaga',
    descricao: 'Valor, instruções de pagamento e link para enviar o comprovante.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>Recebemos sua inscrição em <strong>{{evento.titulo}}</strong>. Para confirmar a vaga, conclua o pagamento.`),
      B.orientacao(l),
      B.dados(l),
      B.cartao(l),
      B.botoes(l, ['Enviar comprovante', '{{inscricao.linkConsulta}}']),
    ],
  },
  {
    finalidade: 'CONFIRMACAO_INSCRICAO',
    rotulo: 'Inscrição confirmada',
    titulo: 'Tudo certo, {{participante.primeiroNome}}!',
    assunto: 'Inscrição confirmada: {{evento.titulo}}',
    preHeader: 'Guarde o QR code: ele é a sua entrada no dia {{evento.dataInicio | data:"dd/MM"}}',
    descricao: 'Confirmação com o cartão do evento, o QR code e o botão de agenda.',
    corpo: (l) => [
      l === 'moderno' ? B.banner(l) : null,
      B.texto(l, `Sua inscrição em <strong>{{evento.titulo}}</strong> está confirmada. Esperamos você!`),
      B.cartao(l),
      B.qrcode(l),
      B.botoes(l, AO_VIVO, VER, AGENDA),
    ],
  },
  {
    finalidade: 'PAGAMENTO_CONFIRMADO',
    rotulo: 'Pagamento confirmado',
    titulo: 'Pagamento confirmado',
    assunto: 'Pagamento confirmado: {{evento.titulo}}',
    preHeader: 'Sua vaga está garantida. Guarde o QR code para a entrada',
    descricao: 'Pagamento recebido, vaga garantida, com o QR code de entrada.',
    corpo: (l) => [
      l === 'moderno' ? B.banner(l) : null,
      B.texto(l, `${OLA}<br><br>Recebemos o pagamento de <strong>{{inscricao.valor}}</strong>. Sua vaga em <strong>{{evento.titulo}}</strong> está garantida.`),
      B.cartao(l),
      B.qrcode(l),
      B.botoes(l, VER, AGENDA),
    ],
  },
  {
    finalidade: 'LEMBRETE',
    rotulo: 'Lembrete',
    titulo: 'Falta pouco para {{evento.titulo}}',
    assunto: 'Lembrete: {{evento.titulo}} em {{evento.dataInicio | data:"dd/MM"}}',
    preHeader: 'Começa às {{evento.horaInicio}}. Leve o QR code da sua inscrição',
    descricao: 'Alguns dias antes: data, local, transmissão e QR code.',
    corpo: (l) => [
      l === 'moderno' ? B.banner(l) : null,
      B.texto(l, `${OLA}<br><br>Este é um lembrete: <strong>{{evento.titulo}}</strong> começa em {{evento.dataInicio}}, às {{evento.horaInicio}}.`),
      B.cartao(l),
      B.qrcode(l),
      B.botoes(l, AO_VIVO, AGENDA),
    ],
  },
  {
    finalidade: 'LISTA_ESPERA',
    rotulo: 'Lista de espera',
    titulo: 'Você está na lista de espera',
    assunto: 'Lista de espera: {{evento.titulo}}',
    preHeader: 'Avisaremos por e-mail se uma vaga abrir',
    descricao: 'Posição na lista de espera e aviso de que a vaga pode abrir.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>As vagas de <strong>{{evento.titulo}}</strong> estão ocupadas, mas sua inscrição entrou na lista de espera.`),
      B.orientacao(l),
      B.cartao(l),
      B.botoes(l, VER),
    ],
  },
  {
    finalidade: 'VAGA_LIBERADA',
    rotulo: 'Vaga liberada',
    titulo: 'Abriu uma vaga para você',
    assunto: 'Abriu uma vaga para você: {{evento.titulo}}',
    preHeader: 'Sua inscrição saiu da lista de espera. Veja o próximo passo',
    descricao: 'Saída da lista de espera, com o próximo passo.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>Boa notícia: abriu uma vaga em <strong>{{evento.titulo}}</strong> e ela é sua.`),
      B.orientacao(l),
      B.cartao(l),
      B.botoes(l, VER),
    ],
  },
  {
    finalidade: 'CANCELAMENTO_INSCRICAO',
    rotulo: 'Inscrição cancelada',
    titulo: 'Sua inscrição foi cancelada',
    assunto: 'Inscrição cancelada: {{evento.titulo}}',
    preHeader: 'Inscrição {{inscricao.codigo}} cancelada',
    descricao: 'Cancelamento ou recusa, com o motivo quando houver.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>Sua inscrição em <strong>{{evento.titulo}}</strong> (código {{inscricao.codigo}}) foi cancelada.`),
      B.motivo(l),
      B.texto(l, `Se acha que houve um engano, responda a este e-mail ou fale com a {{unidade.nome}}.`),
      B.botoes(l, PAGINA),
    ],
  },
  {
    finalidade: 'CANCELAMENTO_EVENTO',
    rotulo: 'Evento cancelado',
    titulo: '{{evento.titulo}} foi cancelado',
    assunto: 'Evento cancelado: {{evento.titulo}}',
    preHeader: 'Lamentamos o transtorno. Veja o que acontece com sua inscrição',
    descricao: 'Aviso aos inscritos quando o evento é cancelado.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>Lamentamos informar que o evento <strong>{{evento.titulo}}</strong>, previsto para {{evento.dataInicio}}, foi cancelado. Sua inscrição foi cancelada automaticamente.`),
      B.motivo(l),
      B.texto(l, `Se você fez algum pagamento, a equipe da {{unidade.nome}} entrará em contato sobre a devolução.`),
      B.botoes(l, VER),
    ],
  },
  {
    finalidade: 'CERTIFICADO_DISPONIVEL',
    rotulo: 'Certificado',
    titulo: 'Seu {{certificado.documento}} está pronto',
    assunto: 'Seu {{certificado.documento}}: {{evento.titulo}}',
    preHeader: 'O PDF está em anexo, com código de validação',
    descricao: 'Envio do certificado em PDF, com código e link de validação.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>Obrigado por participar de <strong>{{evento.titulo}}</strong>. O seu {{certificado.documento}} está em anexo, em PDF.`),
      B.certificado(l),
      B.botoes(l, ['Validar {{certificado.documento}}', '{{certificado.urlValidacao}}']),
    ],
  },
  {
    finalidade: 'COMUNICADO_PARTICIPANTES',
    rotulo: 'Comunicado',
    titulo: 'Título do comunicado',
    assunto: 'Comunicado: {{evento.titulo}}',
    preHeader: 'Informações importantes sobre o evento',
    descricao: 'Base para comunicados da equipe aos inscritos.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>Escreva aqui o comunicado para os participantes de <strong>{{evento.titulo}}</strong>. Seja direto e destaque o que muda e o que a pessoa precisa fazer.`),
      B.cartao(l),
      B.botoes(l, PAGINA),
    ],
  },
  {
    finalidade: 'CONVITE_PALESTRANTE',
    rotulo: 'Convite',
    titulo: 'Convite para {{evento.titulo}}',
    assunto: 'Convite para participar de {{evento.titulo}}',
    preHeader: 'A {{unidade.nome}} gostaria de contar com você',
    descricao: 'Base para o convite à equipe do evento (palestrantes e convidados).',
    corpo: (l) => [
      B.texto(l, `Prezado(a) {{participante.nome}},<br><br>A {{unidade.nome}} tem a honra de convidar você para participar de <strong>{{evento.titulo}}</strong>. Descreva aqui o tema, o formato da participação e o que esperamos.`),
      B.cartao(l),
      B.texto(l, `Atenciosamente,<br><strong style="color:${NAVY};">{{comissao.nome | "Equipe do evento"}}</strong><br>{{unidade.nome}}`),
    ],
  },
];

// Divulgacao: base das campanhas do evento (com descadastro no rodape, como todo comunicado)
const DIVULGACAO = [
  {
    slug: 'novidades',
    rotulo: 'Novidades',
    titulo: 'Novidades sobre {{evento.titulo}}',
    assunto: 'Novidades: {{evento.titulo}}',
    preHeader: 'Veja o que há de novo no evento',
    descricao: 'Aviso de novidades do evento, com banner, cartão do evento e agenda.',
    corpo: (l) => [
      B.banner(l),
      B.texto(l, `${OLA}<br><br>Temos novidades sobre <strong>{{evento.titulo}}</strong>. Conte aqui o que mudou ou o que foi confirmado: novos palestrantes, local, horário ou materiais.`),
      B.cartao(l),
      B.botoes(l, PAGINA, AGENDA),
    ],
  },
  {
    slug: 'programacao',
    rotulo: 'Programação',
    titulo: 'A programação está no ar',
    assunto: 'Programação de {{evento.titulo}}',
    preHeader: 'Confira os horários e organize o seu dia',
    descricao: 'Divulgação da programação, com link da página, transmissão e agenda.',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>A programação de <strong>{{evento.titulo}}</strong> está pronta. Destaque aqui os temas e os horários principais e convide a pessoa a conferir tudo na página do evento.`),
      B.cartao(l),
      B.botoes(l, ['Ver a programação', '{{evento.link}}'], AO_VIVO, AGENDA),
    ],
  },
  {
    slug: 'agradecimento',
    rotulo: 'Obrigado',
    titulo: 'Obrigado pela participação',
    assunto: 'Obrigado por participar de {{evento.titulo}}',
    preHeader: 'Materiais, certificado e os próximos passos',
    descricao: 'Depois do evento: agradecimento, materiais e certificado (quando houver).',
    corpo: (l) => [
      B.texto(l, `${OLA}<br><br>Obrigado por participar de <strong>{{evento.titulo}}</strong>. Compartilhe aqui os materiais, as gravações e o que vem por aí.`),
      secao(l, col(t(`Seu certificado já está disponível. Código de validação: <strong style="color:${NAVY};">{{certificado.codigo}}</strong>`, ` container-background-color="${LINHAS[l].destaque}" padding="12px 20px"`)), {
        padding: '8px 41px 0',
        cond: 'certificado.codigo',
      }),
      B.botoes(l, ['Validar certificado', '{{certificado.urlValidacao}}', { cond: 'certificado.codigo' }], PAGINA),
    ],
  },
];

const kebab = (s) => s.toLowerCase().replace(/_/g, '-');
const definicoes = [];
for (const l of Object.keys(LINHAS)) {
  for (const f of FINALIDADES) {
    const chave = `evento-${l}-${kebab(f.finalidade)}`;
    writeFileSync(join(dir, `${chave}.mjml`), documento(l, f.rotulo, f.titulo, f.corpo(l)));
    definicoes.push({
      chave,
      nome: `${f.rotulo} · ${LINHAS[l].nome}`,
      descricao: f.descricao,
      finalidade: f.finalidade,
      linha: l,
      assunto: f.assunto,
      preHeader: f.preHeader,
      padrao: l === 'institucional',
      escopo: 'EVENTO_TRANSACIONAL',
    });
  }
  for (const d of DIVULGACAO) {
    const chave = `evento-${l}-divulgacao-${d.slug}`;
    writeFileSync(join(dir, `${chave}.mjml`), documento(l, d.rotulo, d.titulo, d.corpo(l), true));
    definicoes.push({
      chave,
      nome: `${d.rotulo} · ${LINHAS[l].nome}`,
      descricao: d.descricao,
      finalidade: 'COMUNICADO_PARTICIPANTES',
      linha: l,
      assunto: d.assunto,
      preHeader: d.preHeader,
      padrao: false,
      escopo: 'EVENTO_DIVULGACAO',
    });
  }
}
writeFileSync(join(dir, 'templates.json'), JSON.stringify(definicoes, null, 2) + '\n');
console.log(`${definicoes.length} templates gerados em ${dir}`);

// Compila os templates de fabrica (src/main/resources/mailing/templates e eventos/emails, *.mjml) para HTML.
// Rode depois de alterar um .mjml (precisa do Node 20+):
//   npm i --no-save mjml@4.18.0 && node scripts/compilar-templates-mailing.mjs
// O HTML leva o hash do MJML de origem; o teste TemplatesFabricaTest falha se o HTML ficar desatualizado.
import { createHash } from 'node:crypto';
import { readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { join } from 'node:path';

const require = createRequire(join(process.cwd(), 'package.json'));
const mjml2html = require('mjml');
const pastas = ['src/main/resources/mailing/templates', 'src/main/resources/eventos/emails'];
const fonts = { Inter: 'https://fonts.googleapis.com/css2?family=Inter:wght@400;600;700&display=swap' };

for (const dir of pastas)
for (const arquivo of readdirSync(dir).filter((f) => f.endsWith('.mjml')).sort()) {
  const fonte = readFileSync(join(dir, arquivo), 'utf8');
  const r = mjml2html(fonte, { validationLevel: 'strict', fonts, keepComments: false });
  const hash = createHash('sha256').update(fonte, 'utf8').digest('hex');
  writeFileSync(join(dir, arquivo.replace(/\.mjml$/, '.html')), `<!-- mjml-sha256:${hash} -->\n${r.html}`);
  console.log(`${arquivo} -> ${arquivo.replace(/\.mjml$/, '.html')} (${r.html.length} bytes)`);
}

# Nexordem — Backend

API da Gestão Institucional da OAB/DF: unidades (sede e subseções), comissões temáticas, pessoas
(advogados, estudantes, ouvintes e outros tipos cadastráveis), vínculos com cargos, inscrições públicas,
painel por unidade, exportação em Excel e auditoria. Inclui o **módulo de eventos**: agenda pública,
inscrições com lotes e descontos, pagamentos, check-in por QR code, presença por sessão, e-mails automáticos e
campanhas, certificados em PDF com validação pública, painel e relatórios do evento
(detalhes em [docs/eventos.md](docs/eventos.md)) e o **módulo de mailing**: contatos, campanhas com editor
visual, rastreamento e LGPD (instalação, SPF/DKIM/DMARC e entregabilidade em [docs/mailing.md](docs/mailing.md)).

A plataforma funciona como um **hub de sistemas**: várias empresas, cada uma com os sistemas liberados pelo
administrador master e usuários com perfil por sistema. O modelo e o passo a passo para plugar um sistema novo
estão em [docs/hub-sistemas.md](docs/hub-sistemas.md).

O frontend Angular está em [Nexordem_front](https://github.com/AirtonSouza10/Nexordem_front).

## Stack

- Java 25, Spring Boot 4.2 (Web MVC, Data JPA, Validation, Security, Actuator)
- Spring Security + JWT (auth0 java-jwt, mesmo padrão do JWTSpring3) com access token curto e refresh token
- PostgreSQL 17 + Flyway (migrations em `src/main/resources/db/migration`)
- MapStruct, Lombok, springdoc-openapi (Swagger), Apache POI (planilhas .xlsx)
- Eventos: JMustache (variáveis dos e-mails e certificados), jsoup (limpeza do HTML), OpenHTMLtoPDF + PDFBox
  (certificados e lista de presença em PDF), ZXing (QR codes), Spring Mail (SMTP)
- Testes: JUnit 5, MockMvc, Testcontainers (PostgreSQL) e GreenMail (SMTP falso)

## Pré-requisitos

- JDK 25 (`JAVA_HOME` apontando para ele)
- Docker (para o PostgreSQL e para os testes)
- Maven não é necessário: use o wrapper `./mvnw` (ou `mvnw.cmd` no Windows)

## Como rodar

1. Copie `.env.example` para `.env` e preencha (o `.env` não vai para o Git).
2. Suba o PostgreSQL e o Mailpit: `docker compose up -d` (PostgreSQL na porta 5434, dados no volume
   `nexordem-pgdata`; Mailpit com SMTP na 1025).
3. Rode a API: `./mvnw spring-boot:run` (porta 8080).
4. Abra o Swagger: http://localhost:8080/swagger-ui.html. Faça login em `POST /api/v1/auth/login`,
   copie o `accessToken` e use o botão **Authorize**.
5. Veja os e-mails enviados em desenvolvimento no Mailpit: http://localhost:8025 (nada sai para a internet).

Os arquivos enviados (banners, comprovantes, assinaturas, fundos de certificado) ficam em `ARQUIVOS_DIR`
(padrão `./arquivos`): inclua essa pasta no backup.

Na primeira execução o Flyway cria as tabelas, a Sede OAB/DF, a subseção Ceilândia, os tipos de pessoa
padrão e o SUPER_ADMIN (`ADMIN_EMAIL` / `ADMIN_SENHA` do `.env`). Troque essa senha depois do primeiro acesso.

Para gerar o jar: `./mvnw clean package` e depois `java -jar target/nexordem-back-*.jar`
(as variáveis podem vir do ambiente em vez do `.env`).

## Variáveis de ambiente

| Variável | Para que serve | Padrão |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | conexão com o PostgreSQL | `jdbc:postgresql://localhost:5432/nexordem`, `nexordem`, sem senha |
| `JWT_SECRET` | segredo HMAC do JWT (mínimo 32 caracteres) | obrigatório |
| `JWT_ACCESS_MINUTOS`, `JWT_REFRESH_HORAS` | validade dos tokens | 15 min, 168 h |
| `ADMIN_NOME`, `ADMIN_EMAIL`, `ADMIN_SENHA` | administrador da OAB/DF (SUPER_ADMIN) criado na primeira execução | `ADMIN_SENHA` obrigatória |
| `MASTER_EMAIL`, `MASTER_SENHA`, `MASTER_NOME` | administrador master do hub (dono da plataforma), criado na subida se ainda não existir; sem e-mail ou senha, nada é criado. Senha com pelo menos 8 caracteres | vazio |
| `HUB_CONTATO_EMAIL` | e-mail que recebe os pedidos do "Fale conosco" da página pública; vazio = só grava no banco | vazio |
| `HUB_CONTATO_LIMITE`, `HUB_CONTATO_JANELA_MINUTOS` | limite de envios do "Fale conosco" por IP | 5 a cada 60 min |
| `CORS_ORIGENS` | origens do frontend, separadas por vírgula | `http://localhost:4200` |
| `INSCRICAO_LIMITE`, `INSCRICAO_JANELA_MINUTOS` | limite de envios do formulário público por IP | 5 a cada 10 min |
| `SWAGGER_HABILITADO` | liga/desliga o Swagger (desligue em produção) | `true` |
| `ARQUIVOS_DIR` | pasta dos arquivos enviados (banners, comprovantes, assinaturas, fundos de certificado) | `./arquivos` |
| `FRONT_URL` | endereço do frontend, usado nos links públicos, QR codes, validação de certificado e descadastro | `http://localhost:4200` |
| `TURNSTILE_SECRET`, `TURNSTILE_SITE_KEY` | captcha Cloudflare Turnstile nos formulários públicos de eventos (vazio = desligado) | vazio |
| `MAIL_HOST`, `MAIL_PORT` | servidor SMTP (em desenvolvimento, o Mailpit) | `localhost`, `1025` |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_STARTTLS` | autenticação no SMTP de produção (ex.: porta 587 + STARTTLS) | vazio, `false`, `false` |
| `API_URL` | endereço público da API; o logotipo nos e-mails usa URL absoluta | `http://localhost:8080` |
| `EMAIL_LOGO_INLINE` | `true` anexa o logotipo em cada e-mail (Content-ID) em vez de usar a URL | `false` |
| `MAIL_FROM` | remetente dos e-mails | `Nexordem <nao-responda@nexordem.local>` |
| `EMAIL_ENVIO_HABILITADO` | `false` deixa os e-mails na fila sem enviar (útil em homologação) | `true` |
| `EMAIL_LIMITE_POR_MINUTO`, `EMAIL_MAX_TENTATIVAS` | ritmo da fila de e-mails e tentativas antes de marcar falha | 30, 3 |
| `CHROMIUM_PATH` | executável do Chromium (headless shell) que gera os certificados do editor visual; vazio = procura em `PLAYWRIGHT_BROWSERS_PATH` (padrão `/opt/pw-browsers`) | vazio |
| `CHROMIUM_PAGINAS` | quantos navegadores geram certificados do editor visual em paralelo (cada um usa ~150 MB) | 2 |
| `CERTIFICADO_EMISSAO_PARALELO` | quantos certificados a emissão em lote gera ao mesmo tempo | 3 |

**Certificados do editor visual (Chromium).** O PDF sai de um Chromium headless controlado pelo Playwright Java,
com a mesma função de render do editor do front (`resources/certificados/render/render-certificado.js`, gerado por
`npm run certificado:render` no front; não edite à mão). No servidor, instale o navegador uma vez:
`npx playwright@1.63.0 install --with-deps chromium-headless-shell` (ou use uma imagem com `/opt/pw-browsers`) e,
se ficar em outro lugar, aponte `CHROMIUM_PATH`. A página do Chromium não acessa a rede: só as fontes embutidas e os
arquivos do próprio sistema, servidos pelo backend. Os navegadores fecham depois de 5 minutos parados.

`JWT_SECRET` também assina os links de descadastro dos e-mails de campanha: trocar o segredo invalida os links
já enviados.

## Perfis e escopo

| Perfil | Acesso |
|---|---|
| `SUPER_ADMIN` | tudo: unidades, gestores, tipos de pessoa, auditoria |
| `GESTOR` | só as unidades a que está vinculado (gestor de uma sede também vê as subseções dela): comissões, pessoas, vínculos, inscrições, painel e exportações |
| público | formulário de inscrição (`/api/v1/publico/**`) |

O escopo é aplicado no backend: pedir dados de outra unidade devolve 403.

## Regras de negócio principais

- Cada cargo de diretoria (Presidente, Vice, Secretário(a)-Geral, Secretário(a) Adjunto(a)) é único por comissão entre os vínculos aprovados.
- O tipo da pessoa define os cargos possíveis: tipos "Membro" exigem OAB e podem ou não ocupar diretoria; "Estudante" só cargo Estudante; "Ouvinte" só cargo Ouvinte. Novos tipos são cadastrados pelo SUPER_ADMIN.
- A mesma pessoa não entra duas vezes na mesma comissão.
- O status da diretoria é calculado (OK com os 4 cargos preenchidos, senão "Falta integrantes") e pode ser marcado à mão como "Sem contato".
- Nada é apagado: registros são inativados (`ativo = false`).
- Criações, edições, inativações, aprovações, rejeições, exportações e envios de e-mail ficam na auditoria com quem fez, quando, e os dados antes e depois.
- Eventos: a auditoria cobre mudanças de preço (lotes e regras de desconto), registro, confirmação, recusa e estorno
  de pagamento, emissão, reemissão e revogação de certificados, envio de certificados por e-mail, criação,
  cancelamento e reenvio de campanhas, e a exportação dos relatórios.

## Segurança e LGPD

- Senhas com BCrypt; JWT com expiração curta e refresh token.
- CPF mascarado nas listagens e nas planilhas (`***.456.789-**`); completo só na ficha da pessoa.
- Formulário público com limite de envios por IP e campo "isca" contra robôs.
- Dados pessoais não são escritos nos logs. Segredos só no `.env` ou em variáveis de ambiente.

## Testes

`./mvnw test` — precisa do Docker aberto (os testes de integração sobem um PostgreSQL com Testcontainers).
Cobrem as regras de cargo, o escopo por unidade (gestor de uma unidade não acessa outra), inscrição e aprovação,
tipos de pessoa, painel, exportação e auditoria e, nos eventos, o motor de descontos, inscrições e pagamentos,
check-in e presença, e-mails (com GreenMail, sem SMTP real), certificados, campanhas e relatórios.

## Estrutura

```
src/main/java/com/nexordem
  config/       OpenAPI e web
  controller/   endpoints REST (prefixo /api/v1)
  dto/          entrada e saída da API (entidades nunca são expostas)
  entidade/     entidades JPA
  enumerator/   enums de domínio
  exceptions/   erros padronizados {codigo, mensagem, campos[]}
  mapper/       MapStruct
  repository/   Spring Data JPA
  security/     JWT, filtros, escopo por unidade, limite do formulário público
  service/      regras de negócio
  utils/        CPF, textos, geração de .xlsx
src/main/java/db/migration   migration Java do SUPER_ADMIN (V3)
src/main/resources/db/migration   migrations SQL
scripts/      importação das planilhas de Ceilândia
```

## Endpoints

| Método | Rota | Acesso |
|---|---|---|
| POST | `/api/v1/auth/login` | público |
| POST | `/api/v1/auth/refresh` | público (refresh token) |
| GET | `/api/v1/auth/me` | autenticado |
| GET | `/api/v1/unidades` | autenticado (gestor vê as suas e as subseções da sua sede) |
| GET | `/api/v1/unidades/{id}` | autenticado (403 fora do escopo) |
| POST/PUT | `/api/v1/unidades`, `/api/v1/unidades/{id}` | SUPER_ADMIN; gestor da sede só para subseções |
| PATCH | `/api/v1/unidades/{id}/status` | idem (inativar/reativar) |
| GET/POST/PUT | `/api/v1/usuarios`, `/api/v1/usuarios/{id}` | SUPER_ADMIN |
| PATCH | `/api/v1/usuarios/{id}/status` | SUPER_ADMIN |
| GET/POST | `/api/v1/unidades/{id}/comissoes` | SUPER_ADMIN e GESTOR (escopo da unidade) |
| GET/PUT | `/api/v1/comissoes/{id}` | idem |
| PATCH | `/api/v1/comissoes/{id}/status`, `/api/v1/comissoes/{id}/status-diretoria` | idem |
| GET/POST | `/api/v1/comissoes/{id}/vinculos` (filtros `grupo`, `status`, `termo`) | idem |
| PUT/DELETE | `/api/v1/vinculos/{id}` (DELETE inativa o vínculo) | idem |
| GET/POST | `/api/v1/pessoas` (filtros `termo`, `tipo`, `ativo`, `unidadeId`) | SUPER_ADMIN e GESTOR |
| GET | `/api/v1/pessoas/documento?cpf=` ou `?oabNumero=&oabUf=` | idem (204 se não existir) |
| GET/PUT | `/api/v1/pessoas/{id}`, GET `/api/v1/pessoas/{id}/vinculos` | idem |
| PATCH | `/api/v1/pessoas/{id}/status` | idem |
| GET | `/api/v1/publico/unidades`, `/api/v1/publico/unidades/{id}/comissoes` | público |
| POST | `/api/v1/publico/inscricoes` | público (limite de envios por IP: `INSCRICAO_LIMITE` a cada `INSCRICAO_JANELA_MINUTOS`) |
| GET | `/api/v1/inscricoes` (filtros `status`, `unidadeId`, `comissaoId`, `tipo`, `de`, `ate`, `termo`) | SUPER_ADMIN e GESTOR (escopo) |
| POST | `/api/v1/vinculos/{id}/aprovar` (cargo opcional), `/api/v1/vinculos/{id}/rejeitar` (motivo opcional) | idem |
| POST | `/api/v1/inscricoes/aprovar-lote`, `/api/v1/inscricoes/rejeitar-lote` | idem (cada item é processado separadamente) |
| GET | `/api/v1/tipos-pessoa` | autenticado |
| POST/PUT | `/api/v1/tipos-pessoa`, `/api/v1/tipos-pessoa/{id}` (nome, cargo padrão MEMBRO/ESTUDANTE/OUVINTE, diretoria, formulário público) | SUPER_ADMIN |
| PATCH | `/api/v1/tipos-pessoa/{id}/status` (tipos padrão do sistema não podem ser inativados) | SUPER_ADMIN |
| GET | `/api/v1/publico/tipos-pessoa` (tipos ativos marcados para o formulário) | público |
| GET | `/api/v1/dashboard/unidades/{id}` (totais e uma linha por comissão ativa) | SUPER_ADMIN e GESTOR (escopo) |
| GET | `/api/v1/exportacao/unidades/{id}/comissoes` (.xlsx: resumo, integrantes e uma aba por comissão) | SUPER_ADMIN e GESTOR (escopo) |
| GET | `/api/v1/exportacao/pessoas`, `/api/v1/exportacao/inscricoes` (.xlsx, mesmos filtros das listagens) | idem |
| GET | `/api/v1/auditoria` (filtros `entidade`, `entidadeId`, `usuarioId`, `acao`, `de`, `ate`; mais recentes primeiro) | SUPER_ADMIN |
| GET | `/api/v1/auditoria/entidades` | SUPER_ADMIN |

As exportações saem com CPF mascarado, até 20.000 linhas, e cada uma fica registrada na auditoria (só os filtros usados).

### Eventos

As rotas do módulo de eventos estão todas no Swagger, agrupadas pelas tags "Eventos: ...". Resumo:

| Rota base | O que faz |
|---|---|
| `/api/v1/eventos` | eventos (a listagem traz vagas ocupadas e valor arrecadado), sessões, equipe, publicação |
| `/api/v1/eventos/{id}/lotes`, `/regras-desconto`, `/simular-preco` | ingressos, descontos e simulação de preço |
| `/api/v1/eventos/{id}/inscricoes` | inscrições, pagamentos, comprovantes, importação e exportação .xlsx |
| `/api/v1/eventos/{id}/presencas`, `/checkin` | check-in por QR code e presença por sessão |
| `/api/v1/categorias-participante`, `/api/v1/regras-desconto`, `/api/v1/modelos-email`, `/api/v1/modelos-certificado` | cadastros compartilhados: categorias, descontos padrão e modelos |
| `/api/v1/eventos/{id}/emails`, `/emails-automaticos`, `/envios-email` | e-mails automáticos, fila e campanhas |
| `/api/v1/eventos/{id}/certificados` | configuração, modelo por tipo, personalização para o evento (`/personalizacao/{tipo}`), emissão, PDF, ZIP, revogação e envio por e-mail |
| `/api/v1/certificados/templates`, `/api/v1/certificados/fontes` | templates do editor visual (galeria, versões, duplicar, miniatura, conversão dos antigos) e fontes da unidade |
| `/api/v1/variaveis` | variáveis disponíveis por contexto (e-mail do evento, Mailing, certificado) |
| `/api/v1/eventos/{id}/relatorios` | painel do evento e exportação .xlsx (`/exportar`) |
| `/api/v1/publico/eventos`, `/publico/inscricoes-evento`, `/publico/certificados/validar/{codigo}`, `/publico/descadastro/{token}` | agenda, inscrição, consulta, validação de certificado e descadastro, sem login |

Detalhes do motor de descontos, das variáveis dos modelos e do fluxo de certificados em [docs/eventos.md](docs/eventos.md);
templates de e-mail e de certificado (editor, renderização, conversão dos antigos) em [docs/templates.md](docs/templates.md).

Erros seguem o formato `{codigo, mensagem, campos[]}`.

## Importação das planilhas de Ceilândia

O script `scripts/importar_ceilandia.py` (Python 3 + openpyxl) lê a planilha consolidada de comissões e a
exportação de inscrições e gera um SQL transacional e idempotente (rodar de novo não duplica nada):

```bash
python -I scripts/importar_ceilandia.py COMISSOES_CONSOLIDADAS.xlsx inscricoes_all.xlsx import.sql
docker cp import.sql nexordem-postgres:/tmp/import.sql
docker exec nexordem-postgres psql -v ON_ERROR_STOP=1 -U nexordem -d nexordem -f /tmp/import.sql
```

O SQL gerado contém dados pessoais: não versionar e apagar depois de aplicar (inclusive `/tmp/import.sql` no container).

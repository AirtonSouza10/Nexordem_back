# Hub de sistemas

Guia para quem mantém a plataforma. O NEXORDEM deixou de ser um sistema de uma empresa só e virou um hub:
várias empresas, cada uma com os sistemas que o administrador master liberou para ela, e cada usuário com
acesso só ao que recebeu. As rotas completas estão no Swagger (tags "Hub: ...").

## Modelo

| Conceito | Onde fica | O que é |
|---|---|---|
| Empresa | tabela `empresa` | Cliente da plataforma (ex.: OAB/DF). Tem `slug` (identificador nas URLs públicas) e `situacao` (`ATIVA` ou `SUSPENSA`). Todos os dados de negócio levam `empresa_id`. |
| Sistema | tabela `sistema` + `CatalogoSistemas` | Um produto do hub. O banco guarda o que o master edita (nome, textos, ícone, cor, vitrine, ativo, ordem). O código guarda o que faz parte do deploy (prefixos de API e perfis aceitos). |
| Liberação | tabela `empresa_sistema` | O sistema liberado para a empresa, com vigência (`inicio`, `fim` opcional) e `situacao`. Fora da vigência ou suspensa, o acesso é bloqueado na hora. Os dados não são apagados. |
| Papel | `usuario.papel` | `ADMIN_MASTER` (dono da plataforma, sem empresa, só o painel master), `ADMIN_EMPRESA` (administra a empresa e tem acesso total aos sistemas liberados para ela) ou `MEMBRO`. |
| Acesso | tabela `usuario_sistema` | Para o membro: em quais sistemas ele entra e com qual perfil em cada um. Um acesso desligado (`ativo = false`) guarda o perfil para quando for religado. |

### Como o acesso é decidido (no back end)

1. O `SecurityFilter` autentica o token e pergunta ao `CatalogoSistemas` qual sistema é dono da rota.
2. Rotas comuns (`/api/v1/auth`, `/usuarios`, `/hub`, `/master`, `/publico`) não pertencem a nenhum sistema e
   usam o papel do usuário.
3. Nas rotas de um sistema, o `AcessoSistemaService` confere, nesta ordem: o usuário não é o master, a empresa
   está ativa, o sistema está ativo, liberado e vigente para a empresa, e o usuário tem acesso a ele. A recusa
   volta como 403 com um código (`EMPRESA_SUSPENSA`, `SISTEMA_NAO_LIBERADO`, `SISTEMA_SEM_ACESSO`).
4. Liberado, o perfil **daquele sistema** vira a autoridade da requisição (`ROLE_<perfil>`). O administrador da
   empresa recebe `SUPER_ADMIN` em todos os sistemas liberados. Por isso os `@PreAuthorize` dos controllers
   continuam iguais.
5. O isolamento entre empresas é feito nos serviços e repositórios: toda consulta filtra pela empresa do
   usuário logado, e um id de outra empresa responde 404.

O login (`/api/v1/auth/login` e `/auth/me`) devolve `papel`, `empresa` e `sistemas` (código, nome, ícone, cor,
rota de entrada e o perfil do usuário em cada um). O front usa isso para o hub, o seletor de sistemas e os
guards, mas a decisão final é sempre do back end.

### Quem faz o quê

| Quem | Onde | Pode |
|---|---|---|
| Administrador master | `/master` (`/api/v1/master/**`) | Criar e editar empresas, suspender e reativar, liberar e retirar sistemas com vigência, criar administradores, redefinir a senha deles, editar o catálogo e consultar a auditoria das ações dos administradores. Não vê os dados das empresas. |
| Administrador da empresa | Usuários (`/usuarios`) e todos os sistemas liberados | Gerenciar usuários e o acesso de cada um aos sistemas, unidades e tudo dentro dos sistemas (como `SUPER_ADMIN`). |
| Membro | Os sistemas que recebeu | O que o perfil dele em cada sistema permite. |

### Auditoria

Toda alteração passa pelo `AuditoriaService` e grava o DTO de antes e de depois (nunca senhas).

- `registrar(...)`: ação de um usuário de empresa; o registro fica na empresa dele.
- `registrarNaEmpresa(empresaId, ...)`: ação do master sobre uma empresa; fica na auditoria daquela empresa,
  para o administrador dela ver. Ações sobre o catálogo de sistemas ficam com `empresa_id` nulo.
- Consulta da empresa: `GET /api/v1/auditoria` (administrador da empresa, só a empresa dele).
- Consulta do master: `GET /api/v1/master/auditoria?autor=&empresaId=&entidade=&acao=&de=&ate=` mostra as
  ações do master e dos administradores das empresas, em todas as empresas ou em uma. As ações dos demais
  usuários não entram nesta consulta (`autor=MEMBRO` responde 422 `AUTOR_INVALIDO`).

### Páginas públicas

- `/` é a landing do hub. Ela lista os sistemas com `ativo` e `na_landing` (`GET /api/v1/publico/sistemas`).
  `/sistemas-nexordem/:codigo` mostra o detalhe de um sistema.
- O formulário "Fale com a gente" envia para `POST /api/v1/publico/contato`. Ele usa honeypot, Turnstile e
  limite por IP, e manda um e-mail para `HUB_CONTATO_EMAIL`.
- As URLs públicas que já existiam continuam iguais (`/agenda`, `/agenda/:slug`, `/validar/:codigo`,
  `/minha-inscricao`, `/inscricao`, `/descadastro/:token`, `/m/...`). A empresa sai do slug ou do registro
  público (`EmpresaPublica`, `EmpresaDaAcaoPublica`).

### Configuração

| Variável | Para quê |
|---|---|
| `MASTER_EMAIL`, `MASTER_SENHA`, `MASTER_NOME` | Cria o administrador master na subida, se ainda não existir. Não há senha fixa no código: sem as variáveis, nada é criado. |
| `HUB_CONTATO_EMAIL` | Destino dos contatos comerciais da landing. Vazio: os contatos são gravados, mas nenhum e-mail sai. |

### Migrações e volta

- V31 a V36 criam o hub: empresa, sistema e liberação; `empresa_id` nos dados; cadastros por empresa;
  `usuario.papel` e `usuario_sistema`; contato comercial.
- Cada uma tem o script de volta em `src/main/resources/db/rollback/` (veja o README da pasta).
- `usuario.perfil` continua gravado e sincronizado (`Usuario.setPerfil`) para facilitar a volta. A remoção
  dessa coluna é um passo futuro, numa migração nova, depois que o hub estiver em produção e estável.

## Passo a passo: plugar um sistema novo

Exemplo: um sistema `FINANCEIRO`, com perfis `TESOUREIRO` e `CONTADOR`.

### 1. Cadastro do sistema (migração)

Crie uma migração nova (`V<próximo>__hub_sistema_financeiro.sql`) com a linha do catálogo:

```sql
INSERT INTO sistema (codigo, nome, descricao_curta, descricao_longa, icone, cor, rota_entrada, ativo, na_landing, ordem)
VALUES ('FINANCEIRO', 'Financeiro', 'Contas a pagar e a receber da sua empresa.', NULL,
        'payments', '#0F766E', '/financeiro', TRUE, FALSE, 2);
```

- `codigo`: maiúsculas, números e `_`. É a chave usada no código e no front.
- `icone`: nome de um ícone do Material Symbols Rounded (veja o passo 7 do front).
- `rota_entrada`: para onde o hub leva o usuário ao abrir o sistema.
- `na_landing = FALSE` até o sistema estar pronto para venda. O master liga depois no catálogo.
- Escreva o script de volta em `db/rollback/` e atualize o README da pasta.
- Nunca altere uma migração já aplicada.

### 2. Perfis

Se o sistema tiver perfis próprios, acrescente-os ao enum `Perfil`. O perfil por sistema fica em
`usuario_sistema.perfil`, que não tem CHECK, então não precisa de migração para isso. A coluna antiga
`usuario.perfil` tem um CHECK, mas só guarda o perfil do sistema atual e não precisa mudar. O `SUPER_ADMIN` é o
perfil do administrador da empresa em qualquer sistema e não precisa ser listado.

### 3. Prefixos de API (`CatalogoSistemas`)

Cada sistema tem um prefixo de API próprio. Acrescente a entrada **antes** da do sistema atual, porque o
`GESTAO_COMISSOES_EVENTOS` responde por todo o `/api/v1/` que sobra:

```java
public static final List<Entrada> SISTEMAS = List.of(
        new Entrada("FINANCEIRO", List.of("/api/v1/financeiro/"), Set.of(Perfil.TESOUREIRO, Perfil.CONTADOR)),
        new Entrada(Sistema.GESTAO_COMISSOES_EVENTOS, List.of("/api/v1/"), Set.of(...)));
```

- O sistema atual não tem prefixo próprio, por motivo histórico. Os sistemas novos precisam de um, para que o
  filtro descubra o dono da rota sem ambiguidade.
- Os perfis listados são os que o administrador da empresa pode dar a um membro neste sistema. A tela de
  usuários e o `UsuarioService` validam por esta lista (`PERFIL_INVALIDO`).
- Uma rota que precisa valer para todos os sistemas (ex.: algo do próprio hub) entra em `COMUNS`, não aqui.

### 4. Back end do sistema

- Pacote próprio (ex.: `com.nexordem.financeiro`), controllers em `@RequestMapping("/api/v1/financeiro/...")`
  com `@PreAuthorize` pelos perfis do sistema (`hasAnyRole('SUPER_ADMIN','TESOUREIRO')`).
- Toda tabela de negócio leva `empresa_id NOT NULL`. Toda consulta filtra pela empresa do usuário logado, e o
  id de outra empresa responde 404.
- Toda alteração chama o `AuditoriaService.registrar(...)`.
- Erros de regra com `NegocioException("CODIGO", "mensagem")`. DTOs como records.
- Testes de integração que provam: um membro sem o sistema recebe 403 `SISTEMA_SEM_ACESSO`; uma empresa sem a
  liberação recebe 403 `SISTEMA_NAO_LIBERADO`; um usuário de outra empresa não vê os dados (404). Use
  `AcessoPorSistemaIntegrationTest` e `IsolamentoEmpresasIntegrationTest` como modelo.

### 5. Rotas do front

No `app.routes.ts` do front, o sistema ganha um bloco próprio com o prefixo dele:

```ts
const FINANCEIRO = 'FINANCEIRO';

{
  path: 'financeiro',
  canActivate: [authGuard, sistemaGuard(FINANCEIRO)],
  data: { sistema: FINANCEIRO },
  loadComponent: () => import('./layout/shell/shell').then((m) => m.Shell),
  children: [
    { path: '', pathMatch: 'full', redirectTo: 'inicio' },
    { path: 'inicio', loadComponent: () => import('./features/financeiro/inicio').then((m) => m.Inicio) },
  ],
},
```

- `sistemaGuard(codigo)` manda o master para `/master` e quem não tem o sistema para `/sistemas?hub=1`.
- `data.sistema` diz ao shell qual sistema está em uso (seletor da barra superior).
- Para limitar telas por perfil, use também `perfilGuard(...)`. O perfil vem do sistema em uso.
- Coloque o bloco antes do bloco `path: ''` do sistema atual e antes do `**`.

### 6. Menu

Hoje o menu lateral (`layout/shell/menu.ts`) é o do sistema atual. Para o sistema novo, crie a lista de seções
dele (ex.: `MENU_FINANCEIRO`) e faça o shell escolher a lista pelo `data.sistema` da rota. Cada item informa os
`perfis` que o veem.

### 7. Cartão no hub e na landing

- **Hub ("Meus sistemas")**: o cartão aparece sozinho para quem recebe o sistema. Ele vem da lista `sistemas`
  do login, com nome, ícone, cor e `rota_entrada` do banco.
- **Landing**: o cartão aparece quando o master marca "Na landing" no catálogo (`/master/sistemas`). O texto
  do detalhe (`/sistemas-nexordem/:codigo`) vem da `descricao_longa`.
- **Ícone**: o front usa uma fonte reduzida do Material Symbols. Se o ícone for novo, inclua o nome dele e rode
  `npm run icones`, que gera de novo `public/assets/fonts/material-symbols-rounded.woff2`.

### 8. Liberar para as empresas

1. No painel master, abra a empresa e libere o sistema, com vigência se quiser.
2. O administrador da empresa já entra com acesso total. Em "Usuários", ele dá o sistema aos membros e escolhe
   o perfil de cada um.
3. Retirar o sistema bloqueia o acesso na hora e mantém os dados.

### Lista de conferência

- [ ] Migração com a linha do `sistema` e o script de volta
- [ ] Perfis no enum `Perfil`
- [ ] Entrada no `CatalogoSistemas`, antes do sistema atual, com prefixo próprio
- [ ] Controllers no prefixo, com `@PreAuthorize`, filtro por empresa e auditoria
- [ ] Testes de 403 por sistema, de liberação e de isolamento entre empresas
- [ ] Rotas do front com `sistemaGuard` e `data.sistema`
- [ ] Menu do sistema
- [ ] Ícone na fonte (`npm run icones`)
- [ ] Textos no catálogo e "Na landing" quando estiver pronto

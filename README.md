# Nexordem — Backend

API da Gestão Institucional da OAB/DF (unidades, comissões, pessoas e vínculos).

**Stack:** Java 25, Spring Boot 4.2, Spring Security + JWT (auth0 java-jwt, mesmo padrão do JWTSpring3, com refresh token), Spring Data JPA, PostgreSQL 17, Flyway, MapStruct, springdoc-openapi.

## Como rodar

1. Crie o arquivo `.env` a partir do `.env.example` (o `.env` não vai para o Git).
2. Suba o PostgreSQL: `docker compose up -d` (porta 5434).
3. Rode a API: `mvn spring-boot:run` (porta 8080).
4. Swagger: http://localhost:8080/swagger-ui.html

Na primeira execução o Flyway cria as tabelas, a Sede OAB/DF, a subseção Ceilândia e o SUPER_ADMIN (`ADMIN_EMAIL` / `ADMIN_SENHA` do `.env`).

## Testes

`mvn test` — precisa do Docker aberto (os testes de integração usam Testcontainers com PostgreSQL).

## Endpoints já disponíveis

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

As exportações saem com CPF mascarado, até 20.000 linhas, e cada uma fica registrada na auditoria (só os filtros usados).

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

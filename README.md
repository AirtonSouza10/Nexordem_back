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

Erros seguem o formato `{codigo, mensagem, campos[]}`.

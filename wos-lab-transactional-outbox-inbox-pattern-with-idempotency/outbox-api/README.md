# outbox-api

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Status](https://img.shields.io/badge/status-implementado-brightgreen.svg)](#status)

Serviço produtor do laboratório [Transactional Outbox + Inbox Pattern with Idempotency](../README.md).
Responsável por receber requisições de criação de pagamento, garantir
idempotência por requisição e persistir o estado de negócio junto ao evento de
domínio na mesma transação de banco de dados — sem publicar diretamente em
nenhum broker de mensageria.

## Responsabilidades

- Validar e deduplicar requisições através de uma chave de idempotência
  (`tb_idempotency`), retornando a resposta original em caso de reenvio.
- Persistir o pagamento (`tb_payments`) e o evento de domínio correspondente
  (`tb_message_outbox`) atomicamente, na mesma transação local.
- Servir como fonte única de verdade para o estado dos pagamentos e para os
  eventos pendentes de publicação — a entrega ao SQS é responsabilidade do
  [`outbox-relay`](../outbox-relay).

## API

### `POST /v1/payments`

**Headers**

| Header | Obrigatório | Descrição |
|---|---|---|
| `Idempotency-Key` | Sim | Chave lógica da requisição, escopada por `X-Client-Id` + operação. |
| `X-Client-Id` | Sim | Identifica o cliente/integração que originou a requisição. |
| `Content-Type` | Sim | `application/json`. |
| `X-Correlation-Id` | Não | Propagado (ou gerado, se ausente) por `CorrelationIdFilter`; devolvido na resposta e usado para filtrar logs — ver [Observabilidade](#observabilidade). |

**Corpo**

```json
{
  "externalReference": "PAY-0001",
  "payerAccountId": "ACC-1001",
  "payeeAccountId": "ACC-2001",
  "amount": 150.75,
  "currency": "BRL",
  "description": "Pagamento de teste"
}
```

**Respostas**

| Cenário | Status | Corpo |
|---|---|---|
| Primeira requisição | `201 Created` | `PaymentResponse` |
| Reenvio com o mesmo payload | `201 Created` | mesma `PaymentResponse` da primeira vez (replay) |
| Reenvio com payload diferente para a mesma chave | `409 Conflict` | `ProblemDetail` (RFC 9457) |
| Payload inválido / header ausente | `400 Bad Request` | `ProblemDetail` |
| Requisição concorrente ainda em processamento após o timeout de espera | `503 Service Unavailable` + `Retry-After` | `ProblemDetail` |

A garantia de idempotência não depende de um `SELECT` prévio: o insert em
`tb_idempotency` é tentado diretamente, e o conflito de unique constraint
`(client_id, operation, idempotency_key)` é o próprio mecanismo de detecção de
concorrência — resolvido por um poll limitado e configurável
(`application.outbox.idempotency.*`).

## Modelo de dados

Migrations gerenciadas por Flyway em
[`src/main/resources/db/migration`](src/main/resources/db/migration):

| Migration | Descrição |
|---|---|
| `V1__create_tb_idempotency.sql` | Registro de requisições por `(client_id, operation, idempotency_key)`, com hash do payload e resposta original persistida. |
| `V2__create_tb_payments.sql` | Estado do pagamento, vinculado 1:1 ao registro de idempotência que o originou, com `version` para concorrência otimista. |
| `V3__create_tb_message_outbox.sql` | Fila transacional de eventos de domínio a serem publicados pelo `outbox-relay`. |

O perfil `local` carrega adicionalmente uma migration repetível
([`db/local/R__seed_local_test_data.sql`](src/main/resources/db/local/R__seed_local_test_data.sql))
com dados de exemplo cobrindo os três estados de idempotência
(`COMPLETED`, `PROCESSING`, `FAILED`).

## Estrutura de pacotes

```
io.github.wesleyosantos91/
├── Application.java
├── web/api/{v1,request,response,mapper,exception,filter}  # controller, DTOs, PaymentApiMapper (MapStruct), RFC 9457, CorrelationIdFilter
├── application/{command,dto,service}                # PaymentService (orquestração + IdempotencyOutcome selado)
├── domain/{model,repository,exception}               # Payment, IdempotencyRecord, contratos de repositório
├── infrastructure/{persistence,config}                # NamedParameterJdbcTemplate + SAVEPOINT/TransactionTemplate + ResilienceConfig
└── core/{util,validation}                             # hash SHA-256 canônico, validação de moeda ISO 4217
```

## Configuração

| Variável | Padrão | Descrição |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/payments` | URL JDBC do PostgreSQL. |
| `DB_USERNAME` | `payments` | Usuário do banco. |
| `DB_PASSWORD` | `payments` | Senha do banco. |
| `AWS_REGION` | `us-east-1` | Região usada pelo cliente SQS. |
| `AWS_ACCESS_KEY_ID` | `test` | Credencial AWS (dummy para uso com LocalStack). |
| `AWS_SECRET_ACCESS_KEY` | `test` | Credencial AWS (dummy para uso com LocalStack). |
| `AWS_SQS_ENDPOINT` | `http://localhost:4566` | Endpoint do SQS (LocalStack em desenvolvimento). |
| `application.outbox.idempotency.ttl` | `24h` | Validade do registro de idempotência. |
| `application.outbox.idempotency.conflict-poll-interval` | `50ms` | Intervalo entre tentativas ao aguardar uma requisição concorrente. |
| `application.outbox.idempotency.conflict-wait-timeout` | `2s` | Tempo máximo de espera antes de responder `503`. |
| `application.outbox.payment.concurrency-limit` | `50` | Limite de escritas concorrentes de pagamento por instância (`@ConcurrencyLimit`). |
| `spring.threads.virtual.enabled` | `true` | Tomcat processa requisições em virtual threads do Java 25. |
| `spring.datasource.hikari.maximum-pool-size` (`DB_POOL_MAX_SIZE`) | `20` | Tamanho máximo do pool de conexões. |
| `spring.datasource.hikari.minimum-idle` (`DB_POOL_MIN_IDLE`) | `5` | Conexões ociosas mínimas mantidas no pool. |
| `logging.structured.format.console` | `ecs` (perfil padrão) / desabilitado (perfil `local`) | Formato JSON estruturado dos logs — ver [Observabilidade](#observabilidade). |
| `management.endpoints.web.exposure.include` | `health,info,metrics` | Endpoints do Actuator expostos — ver [Observabilidade](#observabilidade). |
| `TRACING_SAMPLING_PROBABILITY` | `1.0` | Fração de requisições amostradas para tracing. |
| `OTLP_TRACING_ENDPOINT` | `http://localhost:4318/v1/traces` | Endpoint OTLP/HTTP para onde os traces são exportados (OTel Collector). |
| `OTLP_METRICS_ENDPOINT` | `http://localhost:4318/v1/metrics` | Endpoint OTLP/HTTP para onde as métricas são exportadas (OTel Collector). |

Os valores padrão já são compatíveis com a infraestrutura provisionada pelo
[`docker-compose.yaml`](../docker-compose.yaml) da raiz do repositório.

## Observabilidade

Todo request passa por `CorrelationIdFilter`, que propaga o `X-Correlation-Id`
enviado pelo cliente (gerando um novo apenas se ausente) e grava
`correlationId`/`clientId` no MDC — presentes em todo log emitido durante o
processamento daquele request, inclusive dos beans de resiliência
(`@ConcurrencyLimit`). O mesmo `correlationId` acompanha o evento de outbox
gerado por aquele pagamento, permitindo rastrear o fluxo completo (API →
outbox → `outbox-relay` → SQS → [`inbox-consumer`](../inbox-consumer)) —
detalhes no [README principal](../README.md#logs-estruturados-e-correlação).

Cada requisição HTTP também vira um span de trace (Micrometer Tracing +
OpenTelemetry, `traceId`/`spanId` no MDC), exportado via OTLP para o OTel
Collector e visível em Jaeger/Tempo/Grafana — ver
[Observabilidade](../README.md#observabilidade) no README principal.

`PaymentMetrics` registra `payment.idempotency.outcome.total` (tags
`outcome=fresh|replayed|conflicted`) em `/actuator/metrics` e no Prometheus, e
`/actuator/health` é usado pelo healthcheck do `docker-compose.yaml` — ver
[Métricas e operação](../README.md#métricas-e-operação) no README principal.

## Resiliência

`PaymentService.createPayment(...)` usa `@ConcurrencyLimit` (Spring Framework
Resilience) para limitar a escrita concorrente por instância — ver
[README principal](../README.md#resiliência).

## Como executar

Suba a infraestrutura local (PostgreSQL + LocalStack) a partir da raiz do
repositório antes de iniciar o serviço — veja o [README principal](../README.md#como-executar).

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

A aplicação sobe na porta `8081` e aplica as migrations do Flyway
automaticamente na inicialização.

Alternativamente, via Docker (`Dockerfile` multi-stage, build a partir da raiz
do reactor):

```bash
docker build -f Dockerfile -t outbox-api:local ..
```

## Testes

```bash
./mvnw clean verify
```

- **Unitários** (Surefire, fase `test`): validador de moeda, exceções de
  domínio, `CorrelationIdFilter`, `PaymentMetrics`.
- **Integração** (Failsafe, fases `integration-test`/`verify`, sufixo `*IT`):
  criação, replay, conflito, timeout de idempotência, concorrência (20
  requisições simultâneas) e rollback total — todos via
  [Testcontainers](https://testcontainers.com/) com PostgreSQL real
  (ver `TestcontainersConfiguration`), independente do Docker Compose local.

Cobertura de linha (JaCoCo) atual: **100%**, com gate de 90% mínimo aplicado
no `mvn verify`. Detalhes do setup de qualidade no
[README principal](../README.md#qualidade-e-cobertura).

## Status

Implementado e verificado end-to-end. Fluxo completo (criação, replay,
conflito, validação, timeout de idempotência) coberto por testes automatizados
e validado manualmente contra Postgres e LocalStack reais.

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](../../LICENSE) para mais detalhes.

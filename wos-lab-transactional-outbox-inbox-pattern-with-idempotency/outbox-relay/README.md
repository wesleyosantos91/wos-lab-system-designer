# outbox-relay

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Status](https://img.shields.io/badge/status-implementado-brightgreen.svg)](#status)

Serviço publicador do laboratório [Transactional Outbox + Inbox Pattern with Idempotency](../README.md).
Responsável por fazer o *relay* (polling + publicação) dos eventos gravados pelo
[`outbox-api`](../outbox-api) na tabela de outbox, entregando-os de forma
confiável ao AWS SQS, de onde o [`inbox-consumer`](../inbox-consumer) os consome.

## Responsabilidades

- Fazer polling periódico de `tb_message_outbox` em busca de eventos pendentes
  (`PENDING` ou `FAILED` com nova tentativa liberada), usando a coluna
  `available_at` para agendamento de retentativas.
- Reivindicar um lote de eventos com `SELECT ... FOR UPDATE SKIP LOCKED` numa
  transação curta que **commita antes** de qualquer chamada de rede ao SQS —
  a publicação nunca acontece com uma transação de banco aberta.
- Adquirir lock lógico por evento (`locked_at` / `locked_by`) antes de
  processá-lo, permitindo múltiplas instâncias do relay operando
  concorrentemente sem duplicar publicações.
- Publicar o payload do evento no SQS (com retry automático via `@Retryable`
  para falhas transitórias do SQS) e marcar o registro como `PUBLISHED`
  (com `published_at`) em caso de sucesso, ou `FAILED` (incrementando
  `attempts`, registrando `last_error` e calculando o próximo
  `available_at` com backoff exponencial + jitter) em caso de falha.
- Preservar os campos de correlação (`correlation_id`, `causation_id`,
  `trace_id`) para rastreabilidade ponta a ponta entre o `outbox-api`, o relay
  e o [`inbox-consumer`](../inbox-consumer), consumidor final do evento.
- Recuperar periodicamente eventos presos em `PROCESSING` além do
  `lock-timeout` configurado (instância do relay que reivindicou um lote e
  morreu antes de publicar ou marcar o resultado), devolvendo-os para
  `PENDING` — ver [Resiliência](#resiliência).
- Enviar para a Dead Letter Queue (`payment-events-dlq`) qualquer evento que
  esgote `max-attempts` sem nunca ter sido publicado com sucesso, com um
  payload de diagnóstico próprio (motivo da falha, payload bruto) — ver
  [Dead Letter Queue](../README.md#dead-letter-queue-dlq) no README principal.

## Por que um serviço separado do `outbox-api`?

Separar a escrita transacional (API) da publicação assíncrona (relay) evita
acoplar a latência e a disponibilidade do broker de mensageria ao caminho
crítico da API, e permite escalar, reiniciar ou versionar o worker de
publicação de forma independente da camada que atende requisições de clientes.

## Estrutura de pacotes

```
io.github.wesleyosantos91/
├── Application.java
├── message/sqs                         # OutboxSqsPublisher (Spring Cloud AWS SqsTemplate, @Retryable)
├── application/service                  # OutboxPublisherService, StuckLockRecoveryService, OutboxEventAssembler
├── domain/{model,repository}             # OutboxRecord, contrato de claim/markPublished/markFailed/recoverStuckLocks
├── infrastructure/{persistence,config,metrics}  # SQL explícito do claim, OutboxPublisherProperties, ResilienceConfig, OutboxMetrics
└── core/{mapper,util}                     # OutboxEventMapper (MapStruct), BackoffCalculator
```

`outbox-relay` não expõe uma API REST própria — só o Actuator, já provido
pelo Spring Boot sem controllers customizados.

## Configuração

| Variável | Padrão | Descrição |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/payments` | URL JDBC do PostgreSQL (mesmo banco usado pelo `outbox-api`). |
| `DB_USERNAME` | `payments` | Usuário do banco. |
| `DB_PASSWORD` | `payments` | Senha do banco. |
| `AWS_REGION` | `us-east-1` | Região usada pelo cliente SQS. |
| `AWS_ACCESS_KEY_ID` | `test` | Credencial AWS (dummy para uso com LocalStack). |
| `AWS_SECRET_ACCESS_KEY` | `test` | Credencial AWS (dummy para uso com LocalStack). |
| `AWS_SQS_ENDPOINT` | `http://localhost:4566` | Endpoint do SQS (LocalStack em desenvolvimento). |
| `application.outbox.publisher.enabled` | `true` | Liga/desliga o polling agendado. |
| `application.outbox.publisher.queue-name` | `payment-events` | Nome da fila SQS de destino. |
| `application.outbox.publisher.dead-letter-queue-name` | `payment-events-dlq` | Fila para onde eventos que esgotam `max-attempts` são enviados — ver [Dead Letter Queue](../README.md#dead-letter-queue-dlq) no README principal. |
| `application.outbox.publisher.batch-size` | `20` | Quantidade máxima de eventos reivindicados por ciclo. |
| `application.outbox.publisher.fixed-delay` | `5s` | Intervalo entre execuções do polling agendado. |
| `application.outbox.publisher.max-attempts` | `5` | Tentativas antes de deixar o evento em `FAILED` permanente e enviá-lo para a DLQ. |
| `application.outbox.publisher.backoff-base` / `backoff-max` | `1s` / `5m` | Limites do backoff exponencial com jitter entre tentativas. |
| `application.outbox.publisher.lock-timeout` | `30s` | Idade máxima de um lock (`locked_at`) antes de considerá-lo preso. |
| `application.outbox.publisher.lock-recovery-interval` | `30s` | Intervalo entre execuções do job de recuperação de locks presos. |
| `spring.threads.virtual.enabled` | `true` | O executor do `@Scheduled` roda em virtual threads do Java 25. |
| `spring.datasource.hikari.maximum-pool-size` (`DB_POOL_MAX_SIZE`) | `10` | Tamanho máximo do pool de conexões. |
| `spring.datasource.hikari.minimum-idle` (`DB_POOL_MIN_IDLE`) | `2` | Conexões ociosas mínimas mantidas no pool. |
| `logging.structured.format.console` | `ecs` (perfil padrão) / desabilitado (perfil `local`) | Formato JSON estruturado dos logs — ver [Observabilidade](#observabilidade). |
| `management.endpoints.web.exposure.include` | `health,info,metrics` | Endpoints do Actuator expostos — ver [Observabilidade](#observabilidade). |
| `TRACING_SAMPLING_PROBABILITY` | `1.0` | Fração de ciclos de publicação amostrados para tracing. |
| `OTLP_TRACING_ENDPOINT` | `http://localhost:4318/v1/traces` | Endpoint OTLP/HTTP para onde os traces são exportados (OTel Collector). |
| `OTLP_METRICS_ENDPOINT` | `http://localhost:4318/v1/metrics` | Endpoint OTLP/HTTP para onde as métricas são exportadas (OTel Collector). |

Os valores padrão já são compatíveis com a infraestrutura provisionada pelo
[`docker-compose.yaml`](../docker-compose.yaml) da raiz do repositório.

## Observabilidade

Durante a publicação de cada mensagem, `OutboxPublisherService` grava
`correlationId`/`causationId`/`outboxTraceId`/`outboxEventId` (os mesmos
campos persistidos em `tb_message_outbox`) no MDC, presentes em todo log
daquele ciclo — inclusive do `@Retryable` do `OutboxSqsPublisher`. Isso
permite correlacionar, pelo mesmo `correlationId`, o log de publicação no
relay com o log da requisição original no `outbox-api` — detalhes no
[README principal](../README.md#logs-estruturados-e-correlação).

Cada ciclo `publishBatch()` (claim + publicação do lote) é instrumentado com
`Observation.createNotStarted("outbox.publish.batch", ...)`, virando um span
de trace (Micrometer Tracing + OpenTelemetry, `traceId`/`spanId` no MDC) e um
timer em `/actuator/metrics` — exportado via OTLP e visível em
Jaeger/Tempo/Grafana, ver [Observabilidade](../README.md#observabilidade) no
README principal.

`OutboxMetrics` registra `outbox.publish.total` (tags `outcome=success|failure`),
`outbox.dead_letter.total` e `outbox.lag.seconds` (idade do evento pendente
mais antigo) em `/actuator/metrics` e no Prometheus — ver
[Métricas e operação](../README.md#métricas-e-operação) no README principal.

## Resiliência

`OutboxSqsPublisher.send(...)` usa `@Retryable` (Spring Framework Resilience)
restrito a `SdkException`, para absorver falhas transitórias do SQS sem
esperar pelo próximo ciclo de polling — ver
[README principal](../README.md#resiliência).

`StuckLockRecoveryService` roda em `@Scheduled` (padrão a cada 30s) e devolve
para `PENDING` qualquer linha presa em `PROCESSING` cujo `locked_at` seja mais
antigo que `application.outbox.publisher.lock-timeout` — o caso de uma
instância do relay que reivindicou um lote (`claimBatch`) e morreu antes de
publicar ou marcar o resultado, o que sem esse job deixaria a mensagem presa
indefinidamente (o `claimBatch` só busca `status IN ('PENDING','FAILED')`).

## Como executar

Suba a infraestrutura local (PostgreSQL + LocalStack) e inicie o `outbox-api`
primeiro, para que existam eventos na tabela de outbox — veja o
[README principal](../README.md#como-executar).

```bash
./mvnw spring-boot:run
```

A aplicação sobe na porta `8082`.

Alternativamente, via Docker (`Dockerfile` multi-stage, build a partir da raiz
do reactor):

```bash
docker build -f Dockerfile -t outbox-relay:local ..
```

## Testes

```bash
./mvnw clean verify
```

- **Unitários** (Surefire, fase `test`): `BackoffCalculator`,
  `OutboxEventAssembler` (incluindo o caminho de payload inválido),
  `OutboxMetrics` (contadores e o gauge de lag, incluindo o caminho de erro
  do repositório), `StuckLockRecoveryService`, e `OutboxPublisherService` com
  `OutboxRepository`/`OutboxSqsPublisher`/`OutboxMetrics` mockados (Mockito)
  — cobrindo os caminhos de sucesso, falha e publisher desabilitado sem
  depender de containers.
- **Integração** (Failsafe, fases `integration-test`/`verify`, sufixo `*IT`):
  publicação real de ponta a ponta contra Postgres e um SQS real via
  [Testcontainers](https://testcontainers.com/) (`LocalStackContainer`,
  imagem *community* — sem exigir `LOCALSTACK_AUTH_TOKEN`), incluindo o
  cenário de falha de publicação com `markFailed` + backoff, o envio para a
  DLQ quando um evento com payload corrompido esgota `max-attempts`, a
  recuperação de um evento preso em `PROCESSING`, e duas chamadas
  concorrentes de `publishBatch()` nunca publicando a mesma linha duas vezes.

Cobertura de linha (JaCoCo) atual: **100%**, com gate de 90% mínimo aplicado
no `mvn verify`. Detalhes do setup de qualidade no
[README principal](../README.md#qualidade-e-cobertura).

## Status

Implementado e verificado end-to-end: claim, publicação real no SQS,
marcação de sucesso/falha e backoff testados tanto de forma automatizada
quanto manualmente contra um `outbox-api` real produzindo eventos.

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](../../LICENSE) para mais detalhes.

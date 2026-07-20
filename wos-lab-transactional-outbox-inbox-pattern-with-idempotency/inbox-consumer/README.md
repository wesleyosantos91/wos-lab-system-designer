# inbox-consumer

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Status](https://img.shields.io/badge/status-implementado-brightgreen.svg)](#status)

Serviço consumidor do laboratório [Transactional Outbox + Inbox Pattern with Idempotency](../README.md).
Responsável por consumir os eventos publicados pelo [`outbox-relay`](../outbox-relay) na
fila `payment-events` e aplicar o padrão **Transactional Inbox**: deduplicar cada evento
pelo `eventId` antes de processá-lo, garantindo processamento idempotente mesmo quando o
SQS reentrega a mesma mensagem mais de uma vez.

## Responsabilidades

- Consumir mensagens da fila `payment-events` via `@SqsListener` (Spring Cloud AWS),
  desserializando o corpo JSON diretamente no mesmo `OutboxEventEnvelope` publicado pelo
  `outbox-relay` (contrato definido em [`shared-contracts`](../shared-contracts)).
- Registrar cada evento em `tb_message_inbox` através de um `INSERT ... ON CONFLICT
  (event_id) DO NOTHING`: a constraint `UNIQUE` sobre `event_id` **é** o mecanismo de
  deduplicação — não há checagem prévia (`SELECT` antes do `INSERT`), evitando qualquer
  janela de corrida entre a checagem e a escrita.
- Se o `INSERT` efetivamente gravou a linha, o evento é tratado como novo: é "processado"
  (neste laboratório, o processamento é simulado — log estruturado + métricas, sem lógica
  de domínio real) e a métrica `inbox.process.total{outcome="processed"}` é incrementada.
- Se o `INSERT` não gravou nada (conflito na constraint), o evento já havia sido
  processado antes: nenhuma ação adicional é tomada, a métrica
  `inbox.process.total{outcome="duplicate"}` é incrementada, e a mensagem é confirmada
  (`ack`) normalmente — do ponto de vista do consumidor, um duplicado é um no-op
  bem-sucedido, não uma falha.
- Preservar `correlation_id`/`causation_id` do envelope (populados no MDC durante o
  processamento) para rastreabilidade ponta a ponta com o `outbox-api` e o `outbox-relay`.
- Deixar exceções inesperadas (falha de banco, payload malformado) subirem para o
  listener: a mensagem não é confirmada, o SQS a torna visível novamente após o
  *visibility timeout*, e após `maxReceiveCount` (5, já configurado na fila
  `payment-events` — ver [`localstack/init/01-create-queues.sh`](../localstack/init/01-create-queues.sh))
  ela é movida automaticamente para `payment-events-dlq` pela *redrive policy* nativa do
  SQS — sem necessidade de lógica de DLQ própria na aplicação.

## Por que uma tabela de inbox em vez de só confiar no SQS?

O SQS garante *at-least-once delivery*, não *exactly-once*: uma mensagem processada com
sucesso ainda pode ser reentregue (por exemplo, se o `ack` se perder entre a conclusão do
processamento e a confirmação à fila). Sem um registro durável de "isto já foi
processado", cada redelivery reprocessaria o evento do zero. A tabela `tb_message_inbox`
com constraint `UNIQUE(event_id)` transforma esse *at-least-once* do transporte em
*exactly-once* do ponto de vista do efeito observável — o mesmo raciocínio do
`tb_idempotency` no `outbox-api` ([README principal](../README.md)), só que do lado
consumidor em vez do lado produtor.

## Estrutura de pacotes

```
io.github.wesleyosantos91/
├── Application.java
├── message/sqs                          # PaymentEventSqsListener (@SqsListener)
├── application/service                   # InboxMessageProcessorService
├── domain/{model,repository}              # InboxMessage, contrato insertIfAbsent
└── infrastructure/{persistence,config,metrics}  # JdbcInboxRepository (INSERT...ON CONFLICT), TransactionTemplateConfig, InboxMetrics
```

`inbox-consumer` não expõe uma API REST própria — só o Actuator, já provido pelo Spring
Boot sem controllers customizados.

## Configuração

| Variável | Padrão | Descrição |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/payments` | URL JDBC do PostgreSQL (mesmo banco usado por `outbox-api`/`outbox-relay`). |
| `DB_USERNAME` | `payments` | Usuário do banco. |
| `DB_PASSWORD` | `payments` | Senha do banco. |
| `AWS_REGION` | `us-east-1` | Região usada pelo cliente SQS. |
| `AWS_ACCESS_KEY_ID` | `test` | Credencial AWS (dummy para uso com LocalStack). |
| `AWS_SECRET_ACCESS_KEY` | `test` | Credencial AWS (dummy para uso com LocalStack). |
| `AWS_SQS_ENDPOINT` | `http://localhost:4566` | Endpoint do SQS (LocalStack em desenvolvimento). |
| `INBOX_CONSUMER_QUEUE_NAME` (`application.inbox.consumer.queue-name`) | `payment-events` | Fila SQS consumida pelo `@SqsListener`. |
| `spring.flyway.table` | `flyway_schema_history_inbox` | Tabela de histórico do Flyway própria do módulo — evita conflito de versionamento com a migração do `outbox-api`, que roda contra o mesmo banco `payments` usando a tabela padrão `flyway_schema_history`. |
| `spring.threads.virtual.enabled` | `true` | O container de listeners do SQS roda em virtual threads do Java 25. |
| `spring.datasource.hikari.maximum-pool-size` (`DB_POOL_MAX_SIZE`) | `10` | Tamanho máximo do pool de conexões. |
| `spring.datasource.hikari.minimum-idle` (`DB_POOL_MIN_IDLE`) | `2` | Conexões ociosas mínimas mantidas no pool. |
| `logging.structured.format.console` | `ecs` (perfil padrão) / desabilitado (perfil `local`) | Formato JSON estruturado dos logs — ver [Observabilidade](#observabilidade). |
| `management.endpoints.web.exposure.include` | `health,info,metrics` | Endpoints do Actuator expostos. |
| `TRACING_SAMPLING_PROBABILITY` | `1.0` | Fração de eventos processados amostrados para tracing. |
| `OTLP_TRACING_ENDPOINT` | `http://localhost:4318/v1/traces` | Endpoint OTLP/HTTP para onde os traces são exportados (OTel Collector). |
| `OTLP_METRICS_ENDPOINT` | `http://localhost:4318/v1/metrics` | Endpoint OTLP/HTTP para onde as métricas são exportadas (OTel Collector). |

Os valores padrão já são compatíveis com a infraestrutura provisionada pelo
[`docker-compose.yaml`](../docker-compose.yaml) da raiz do repositório.

## Observabilidade

Durante o processamento de cada evento, `InboxMessageProcessorService` grava
`correlationId`/`causationId`/`outboxEventId` (extraídos do próprio `OutboxEventEnvelope`)
no MDC, presentes em todo log daquele processamento — permitindo correlacionar, pelo
mesmo `correlationId`, o log de consumo aqui com o log de publicação no `outbox-relay` e
o log da requisição original no `outbox-api` — detalhes no
[README principal](../README.md#logs-estruturados-e-correlação).

`InboxMetrics` registra `inbox.process.total` (tags `outcome=processed|duplicate`) e
`inbox.process.latency` (tempo entre `occurredAt` do evento e o instante em que foi
persistido em `tb_message_inbox`, com histograma de percentis habilitado) em
`/actuator/metrics` e no Prometheus — ver
[Métricas e operação](../README.md#métricas-e-operação) no README principal.

## Como executar

Suba a infraestrutura local (PostgreSQL + LocalStack) e inicie `outbox-api` e
`outbox-relay` primeiro, para que existam eventos publicados na fila `payment-events` —
veja o [README principal](../README.md#como-executar).

```bash
./mvnw spring-boot:run
```

A aplicação sobe na porta `8083`.

Alternativamente, via Docker (`Dockerfile` multi-stage, build a partir da raiz do
reactor):

```bash
docker build -f Dockerfile -t inbox-consumer:local ..
```

## Testes

```bash
./mvnw clean verify
```

- **Unitários** (Surefire, fase `test`): `InboxMessageProcessorService` com
  `InboxRepository`/`InboxMetrics` mockados (Mockito) — cobrindo evento novo, evento
  duplicado, mapeamento de campos do envelope para `InboxMessage`, e o ciclo de vida do
  MDC — e `InboxMetrics` (contadores e o timer de latência), sem depender de containers.
- **Integração** (Failsafe, fases `integration-test`/`verify`, sufixo `*IT`): consumo
  real de ponta a ponta contra Postgres e um SQS real via
  [Testcontainers](https://testcontainers.com/) (`LocalStackContainer`, imagem
  *community* — sem exigir `LOCALSTACK_AUTH_TOKEN`): publica um evento na fila e aguarda
  sua persistência em `tb_message_inbox`, e reenvia a mesma mensagem (mesmo `eventId`)
  para confirmar que nenhuma linha duplicada é criada.

## Status

Implementado e verificado end-to-end: consumo real via SQS, deduplicação por `event_id`
e persistência em `tb_message_inbox` testados de forma automatizada.

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](../../LICENSE) para mais detalhes.

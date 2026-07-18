# outbox-relay

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Status](https://img.shields.io/badge/status-implementado-brightgreen.svg)](#status)

Serviço consumidor do laboratório [Transactional Outbox Pattern with Idempotency](../README.md).
Responsável por fazer o *relay* (polling + publicação) dos eventos gravados pelo
[`outbox-api`](../outbox-api) na tabela de outbox, entregando-os de forma
confiável ao AWS SQS.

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
  e os consumidores finais do evento.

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
├── application/service                  # OutboxPublisherService (claim → publica → marca), OutboxEventAssembler
├── domain/{model,repository}             # OutboxRecord, contrato de claim/markPublished/markFailed
├── infrastructure/{persistence,config}    # SQL explícito do claim, OutboxPublisherProperties, ResilienceConfig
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
| `application.outbox.publisher.batch-size` | `20` | Quantidade máxima de eventos reivindicados por ciclo. |
| `application.outbox.publisher.fixed-delay` | `5s` | Intervalo entre execuções do polling agendado. |
| `application.outbox.publisher.max-attempts` | `5` | Tentativas antes de deixar o evento em `FAILED` permanente (replay manual). |
| `application.outbox.publisher.backoff-base` / `backoff-max` | `1s` / `5m` | Limites do backoff exponencial com jitter entre tentativas. |
| `spring.threads.virtual.enabled` | `true` | O executor do `@Scheduled` roda em virtual threads do Java 25. |
| `logging.structured.format.console` | `ecs` (perfil padrão) / desabilitado (perfil `local`) | Formato JSON estruturado dos logs — ver [Observabilidade](#observabilidade). |

Os valores padrão já são compatíveis com a infraestrutura provisionada pelo
[`docker-compose.yaml`](../docker-compose.yaml) da raiz do repositório.

## Observabilidade

Durante a publicação de cada mensagem, `OutboxPublisherService` grava
`correlationId`/`causationId`/`traceId`/`outboxEventId` (os mesmos campos
persistidos em `tb_message_outbox`) mais um `spanId` novo por tentativa de
publicação no MDC, presentes em todo log daquele ciclo — inclusive do
`@Retryable` do `OutboxSqsPublisher`. Isso permite correlacionar, pelo mesmo
`correlationId`, o log de publicação no relay com o log da requisição
original no `outbox-api` — detalhes no
[README principal](../README.md#logs-estruturados-e-correlação).

## Resiliência

`OutboxSqsPublisher.send(...)` usa `@Retryable` (Spring Framework Resilience)
restrito a `SdkException`, para absorver falhas transitórias do SQS sem
esperar pelo próximo ciclo de polling — ver
[README principal](../README.md#resiliência).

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
  `OutboxEventAssembler` (incluindo o caminho de payload inválido), e
  `OutboxPublisherService` com `OutboxRepository`/`OutboxSqsPublisher`
  mockados (Mockito) — cobrindo os caminhos de sucesso, falha e publisher
  desabilitado sem depender de containers.
- **Integração** (Failsafe, fases `integration-test`/`verify`, sufixo `*IT`):
  publicação real de ponta a ponta contra Postgres e um SQS real via
  [Testcontainers](https://testcontainers.com/) (`LocalStackContainer`,
  imagem *community* — sem exigir `LOCALSTACK_AUTH_TOKEN`), incluindo o
  cenário de falha de publicação com `markFailed` + backoff.

Cobertura de linha (JaCoCo) atual: **100%**, com gate de 90% mínimo aplicado
no `mvn verify`. Detalhes do setup de qualidade no
[README principal](../README.md#qualidade-e-cobertura).

## Status

Implementado e verificado end-to-end: claim, publicação real no SQS,
marcação de sucesso/falha e backoff testados tanto de forma automatizada
quanto manualmente contra um `outbox-api` real produzindo eventos.

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](../../LICENSE) para mais detalhes.

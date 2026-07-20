# shared-contracts

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Status](https://img.shields.io/badge/status-implementado-brightgreen.svg)](#status)

Módulo Java puro (sem Spring, sem `spring-boot-maven-plugin`) com os contratos
compartilhados entre [`outbox-api`](../outbox-api), [`outbox-relay`](../outbox-relay)
e [`inbox-consumer`](../inbox-consumer): o formato do evento publicado no SQS,
enums de status/tipo, e metadados de correlação. Não contém repositories nem
regra de negócio — apenas o que produtor, publicador e consumidor precisam
concordar para se entenderem.

## Conteúdo

| Classe | Papel |
|---|---|
| `shared.event.OutboxEventEnvelope` | Formato exato da mensagem publicada no SQS pelo `outbox-relay` e desserializada pelo `inbox-consumer` (`eventId`, `eventType`, `aggregateType`, `payload` etc.). |
| `shared.event.OutboxMessageAttributeKeys` | Nomes das message attributes do SQS (`eventType`, `eventVersion`, `correlationId`, `contentType`). |
| `shared.event.AggregateType` / `PaymentEventType` | Enums do agregado e do tipo de evento (`PAYMENT` / `PAYMENT_CREATED`). |
| `shared.outbox.OutboxStatus` | Espelha o `CHECK` constraint de `tb_message_outbox` (`PENDING`/`PROCESSING`/`PUBLISHED`/`FAILED`) — usado por `outbox-api` e `outbox-relay` para não divergir de string mágica. |
| `shared.correlation.CorrelationContext` | Gera um `correlationId`/`causationId`/`traceId` raiz para uma nova cadeia de eventos; `newRoot(correlationId)` reaproveita um `correlationId` já existente (ex.: de um request HTTP), preservando a correlação entre a chamada de entrada e o evento gerado por ela. |
| `shared.correlation.MdcKeys` | Nomes de chave usados no MDC pelos três módulos, garantindo que os logs estruturados de `outbox-api`, `outbox-relay` e `inbox-consumer` usem os mesmos campos JSON para correlação — ver [Logs estruturados e correlação](../README.md#logs-estruturados-e-correlação). |

`PaymentStatus` e `IdempotencyStatus` propositalmente **não** estão aqui — só o
`outbox-api` toca `tb_payments`/`tb_idempotency`, então esses enums vivem no
domínio dele. Pelo mesmo motivo, um eventual `InboxStatus` também não está
aqui: a tabela `tb_message_inbox` do `inbox-consumer` não precisa de um enum de
status próprio (a presença da linha, deduplicada por `event_id`, já basta —
ver [README do `inbox-consumer`](../inbox-consumer/README.md)).

## Como executar

Este módulo não é executável (sem `Application.java`); ele é uma dependência
compilada e empacotada como jar simples pelo build do repositório:

```bash
./mvnw -pl shared-contracts install
```

## Testes

```bash
./mvnw -pl shared-contracts test
```

Testes unitários (JUnit 5 + AssertJ) cobrindo os records, os enums e a geração
de IDs do `CorrelationContext`. Cobertura de linha (JaCoCo) atual: **100%**,
com o mesmo gate de 90% mínimo aplicado no `mvn verify` do
[repositório](../README.md#qualidade-e-cobertura).

## Status

Implementado. Estável — mudanças aqui afetam o contrato entre `outbox-api`,
`outbox-relay` e `inbox-consumer`, então qualquer alteração de campo deve ser
tratada como uma mudança de contrato (versionar `eventVersion` quando
necessário).

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](../../LICENSE) para mais detalhes.

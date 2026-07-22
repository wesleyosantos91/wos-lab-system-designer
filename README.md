# wos-lab-system-designer

[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)
[![Status](https://img.shields.io/badge/status-em%20evolu%C3%A7%C3%A3o-yellow.svg)](#laboratórios)

Hub de arquitetura de software, **System Design** e **Design Patterns**, focado
em resolver desafios complexos de sistemas distribuídos e cloud-native. Este
repositório centraliza implementações práticas de mensageria, consistência
eventual, tolerância a falhas e boas práticas de engenharia para o
desenvolvimento de microsserviços robustos.

Cada padrão ou desafio arquitetural é explorado em um **laboratório**
independente — um módulo autocontido, com seu próprio código-fonte,
infraestrutura local (Docker Compose) e documentação, permitindo estudar cada
conceito isoladamente e de forma executável.

## Motivação

Sistemas distribuídos trazem desafios que não têm solução trivial: como manter
consistência entre um banco de dados e um broker de mensageria sem
transações distribuídas? Como evitar processar a mesma operação duas vezes
quando um cliente reenvia uma requisição? Como tolerar falhas parciais sem
perder dados ou duplicar efeitos colaterais?

Este repositório existe para responder a essas perguntas com código real,
testável e documentado — não apenas com teoria — servindo tanto como
material de estudo quanto como referência de implementação para decisões de
arquitetura no dia a dia.

## Laboratórios

| Laboratório | Padrão(ões) | Descrição | Status |
|---|---|---|---|
| [`wos-lab-transactional-outbox-inbox-pattern-with-idempotency`](wos-lab-transactional-outbox-inbox-pattern-with-idempotency) | Transactional Outbox, Transactional Inbox, Idempotency Key | Garante consistência entre a escrita de estado de negócio e a publicação de eventos, evitando o problema de *dual write*, com deduplicação de requisições (produtor) e de eventos reentregues (consumidor). | ✅ Fase 1 concluída |
| [`wos-lab-retry-exponential-backoff-jitter`](wos-lab-retry-exponential-backoff-jitter) | Retry, Exponential Backoff, Jitter | Aplica retry declarativo (Spring Framework 7 native resilience) a uma dependência externa instável, com backoff exponencial e jitter para evitar avalanchas de requisições sincronizadas. | ✅ Concluído |

Novos laboratórios serão adicionados progressivamente, cobrindo outros
padrões de sistemas distribuídos (ex.: Saga, CQRS, Circuit Breaker, Event
Sourcing, Distributed Locking).

## Convenções do repositório

- Cada laboratório vive em seu próprio diretório `wos-lab-<nome-do-padrão>`,
  com README próprio detalhando o problema, a arquitetura e como executá-lo.
- A infraestrutura local de cada laboratório é provisionada via Docker
  Compose, com segredos e configuração mantidos fora do controle de versão
  através de arquivos `.env` (nunca commitados) e `.env.example` (template
  versionado).
- Cada laboratório inclui testes automatizados (unitários e de integração,
  geralmente com Testcontainers) que validam o comportamento do padrão
  implementado.

## Como navegar

Acesse o diretório do laboratório de interesse e siga as instruções do README
específico — cada um é independente e pode ser executado isoladamente:

```bash
cd wos-lab-transactional-outbox-inbox-pattern-with-idempotency
```

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](LICENSE) para mais detalhes.

## Autor

**Wesley Santos** — [github.com/wesleyosantos91](https://github.com/wesleyosantos91)

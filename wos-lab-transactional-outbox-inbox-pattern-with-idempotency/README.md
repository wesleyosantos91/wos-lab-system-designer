# Transactional Outbox + Inbox Pattern with Idempotency

[![CI](https://github.com/wesleyosantos91/wos-lab-system-designer/actions/workflows/outbox-lab-ci.yml/badge.svg)](https://github.com/wesleyosantos91/wos-lab-system-designer/actions/workflows/outbox-lab-ci.yml)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](../LICENSE)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-336791.svg)](https://www.postgresql.org/)
[![Coverage](https://img.shields.io/badge/coverage-%E2%89%A590%25-brightgreen.svg)](#qualidade-e-cobertura)
[![Status](https://img.shields.io/badge/status-fase%201%20conclu%C3%ADda-brightgreen.svg)](#status-do-projeto)

Laboratório prático que implementa os padrões **Transactional Outbox** e
**Transactional Inbox** combinados com **chaves de idempotência**, aplicado a um
domínio de pagamentos. O objetivo é demonstrar, com código executável, como garantir
consistência de ponta a ponta em um fluxo assíncrono: da escrita transacional em banco
de dados, passando pela publicação confiável de eventos em um broker de mensageria, até
o processamento idempotente desses eventos do lado do consumidor — sem incorrer no
problema clássico de *dual write* em sistemas distribuídos, nem reprocessar o mesmo
evento duas vezes quando o broker reentrega uma mensagem.

Este repositório faz parte da série **[wos-lab](https://github.com/wesleyosantos91)**,
um hub de laboratórios de arquitetura de software, System Design e Design Patterns
focado em resolver desafios reais de sistemas distribuídos e cloud-native:
mensageria assíncrona, consistência eventual, tolerância a falhas e boas práticas
de engenharia para microsserviços robustos.

## Problema

Em arquiteturas de microsserviços, uma operação de negócio frequentemente precisa
(1) persistir uma mudança de estado no banco de dados **e** (2) notificar outros
serviços através de um evento. Se essas duas escritas ocorrem em sistemas
diferentes (banco de dados e broker) sem coordenação, é possível persistir o
estado e falhar ao publicar o evento — ou vice-versa — quebrando a consistência
entre os serviços.

Some a isso o fato de que clientes (mobile, web, integrações B2B) frequentemente
reenviam requisições após timeouts de rede, e o mesmo pagamento pode ser
processado mais de uma vez se a API não for idempotente.

Do lado consumidor existe um problema simétrico: brokers como o SQS garantem
*at-least-once delivery*, não *exactly-once* — a mesma mensagem pode ser entregue mais
de uma vez (por exemplo, se a confirmação/`ack` se perder depois que o processamento já
terminou). Sem um registro durável de "isto já foi processado", cada redelivery
reprocessaria o evento do zero.

## Solução

- **Transactional Outbox**: a escrita do estado de negócio (`tb_payments`) e o
  registro do evento a ser publicado (`tb_message_outbox`) ocorrem na **mesma
  transação local do banco de dados**, garantindo atomicidade. Um processo
  separado (*relay*) faz o polling da tabela de outbox e publica os eventos de
  forma assíncrona e confiável no broker.
- **Idempotency Key**: cada requisição de criação de pagamento é associada a uma
  chave de idempotência (`tb_idempotency`). O insert é tentado diretamente
  (nunca `SELECT` antes do `INSERT`) dentro de uma transação aninhada
  (`SAVEPOINT`); um conflito de unique constraint é a própria detecção de
  concorrência, resolvida por um poll limitado que decide entre devolver a
  resposta original (replay), sinalizar `409 Conflict` (payload divergente) ou
  `503 Service Unavailable` (requisição concorrente ainda em processamento).
- **Transactional Inbox**: o consumidor final do evento (`inbox-consumer`) registra
  cada mensagem recebida em `tb_message_inbox` por meio de um
  `INSERT ... ON CONFLICT (event_id) DO NOTHING` — a mesma ideia da chave de
  idempotência, só que do lado do consumidor: a constraint `UNIQUE` sobre `event_id` é
  a própria detecção de duplicidade, sem `SELECT` antes do `INSERT` e sem janela de
  corrida. Um evento repetido pelo SQS vira um no-op idempotente em vez de um
  reprocessamento.

## Arquitetura

```mermaid
flowchart LR
    Client["Cliente (mobile / web / B2B)"] -->|"POST /v1/payments\nIdempotency-Key"| API["outbox-api"]

    subgraph DB["PostgreSQL"]
        IDEMP[("tb_idempotency")]
        PAY[("tb_payments")]
        OUTBOX[("tb_message_outbox")]
    end

    API -->|"transação local"| IDEMP
    API -->|"transação local"| PAY
    API -->|"transação local"| OUTBOX

    RELAY["outbox-relay\n(polling worker)"] -->|"SELECT ... FOR UPDATE SKIP LOCKED"| OUTBOX
    RELAY -->|"publica evento"| SQS["AWS SQS\npayment-events\n(LocalStack)"]
    RELAY -->|"marca PUBLISHED / FAILED"| OUTBOX
    RELAY -->|"esgotou max-attempts"| DLQ["payment-events-dlq"]

    SQS -->|"@SqsListener"| INBOX_SVC["inbox-consumer"]
    INBOX_SVC -->|"INSERT ... ON CONFLICT DO NOTHING"| INBOX[("tb_message_inbox")]
    SQS -->|"redrive nativo\napós maxReceiveCount"| DLQ

    API -.->|"contratos de evento"| SHARED["shared-contracts"]
    RELAY -.->|"contratos de evento"| SHARED
    INBOX_SVC -.->|"contratos de evento"| SHARED

    API -.->|"traces/métricas OTLP"| OTEL["OTel Collector"]
    RELAY -.->|"traces/métricas OTLP"| OTEL
    INBOX_SVC -.->|"traces/métricas OTLP"| OTEL
    OTEL -.-> JAEGER["Jaeger"]
    OTEL -.-> TEMPO["Tempo"]
    OTEL -.-> PROM["Prometheus"]
    TEMPO -.->|"span/service-graph metrics"| PROM
    PROM -.->|"alerts"| AM["Alertmanager"]
    PROM -.-> GRAFANA["Grafana"]
    AM -.-> GRAFANA
    JAEGER -.-> GRAFANA
    TEMPO -.-> GRAFANA

    API -.->|"logs (stdout JSON)"| PROMTAIL["Promtail"]
    RELAY -.->|"logs (stdout JSON)"| PROMTAIL
    INBOX_SVC -.->|"logs (stdout JSON)"| PROMTAIL
    PROMTAIL -.-> LOKI["Loki"]
    LOKI -.-> GRAFANA
```

| Componente | Responsabilidade |
|---|---|
| [`outbox-api`](outbox-api) | API REST que recebe requisições de pagamento, resolve idempotência e grava estado + evento na mesma transação. |
| [`outbox-relay`](outbox-relay) | Worker que faz polling da tabela de outbox, publica os eventos pendentes no SQS com retry/backoff e atualiza o status de entrega. |
| [`inbox-consumer`](inbox-consumer) | Worker que consome a fila `payment-events` e deduplica cada evento por `event_id` antes de "processá-lo" (processamento simulado neste laboratório), aplicando o padrão Transactional Inbox. |
| [`shared-contracts`](shared-contracts) | Módulo Java puro com os contratos compartilhados entre os três serviços (envelope de evento, enums, metadados de correlação) — sem repositories nem regra de negócio. |
| PostgreSQL | Fonte única de verdade para o estado de negócio, para os eventos a serem publicados e para os eventos já processados pelo consumidor. |
| LocalStack (SQS) | Emula o AWS SQS localmente para desenvolvimento e testes de integração. |

## Modelo de dados

| Tabela | Papel |
|---|---|
| `tb_idempotency` | Registra cada requisição por `(client_id, operation, idempotency_key)`, com o hash do payload, status (`PROCESSING`/`COMPLETED`/`FAILED`) e a resposta original — permitindo respostas idempotentes em reenvios. |
| `tb_payments` | Estado do pagamento (`PENDING`/`PROCESSING`/`COMPLETED`/`FAILED`/`CANCELLED`), vinculado 1:1 a um registro de idempotência, com `version` para controle de concorrência otimista. |
| `tb_message_outbox` | Fila transacional de eventos de domínio (`aggregate_type`, `event_type`, `payload`), com controle de lock (`locked_at`/`locked_by`) para polling concorrente seguro e rastreabilidade (`correlation_id`/`causation_id`/`trace_id`). |
| `tb_message_inbox` | Registro dos eventos já processados pelo `inbox-consumer`, identificados por `event_id` (`UNIQUE`) — a mesma constraint que implementa a deduplicação, sem `SELECT` prévio. |

As migrations (Flyway) de `outbox-api` estão em
[`outbox-api/src/main/resources/db/migration`](outbox-api/src/main/resources/db/migration),
e um conjunto de dados de exemplo para o perfil `local` está em
[`db/local`](outbox-api/src/main/resources/db/local). O `inbox-consumer` roda contra o
mesmo banco `payments`, mas com sua própria migration em
[`inbox-consumer/src/main/resources/db/migration`](inbox-consumer/src/main/resources/db/migration)
e sua própria tabela de histórico do Flyway (`flyway_schema_history_inbox`, em vez da
`flyway_schema_history` padrão usada por `outbox-api`) — evitando que dois serviços
independentes disputem o mesmo controle de versionamento de schema.

## Stack tecnológica

| Categoria | Tecnologia |
|---|---|
| Linguagem | Java 25 (virtual threads habilitadas, `-XX:+UseCompactObjectHeaders`) |
| Framework | Spring Boot 4.1.0 (Web MVC, JDBC, Validation, Actuator, Scheduling, Resilience) |
| Persistência | PostgreSQL 18 + Flyway, `NamedParameterJdbcTemplate` com SQL explícito (sem JPA/Spring Data) |
| Mapeamento | MapStruct 1.6.3 |
| Mensageria | AWS SQS (via Spring Cloud AWS), emulado localmente com LocalStack |
| Resiliência | Spring Framework Resilience (`@Retryable`, `@ConcurrencyLimit`) |
| Observabilidade | Logs estruturados (JSON/ECS) agregados no Loki (via Promtail); tracing distribuído (Micrometer Tracing + OpenTelemetry, exportado via OTLP) em Jaeger/Tempo, com RED metrics e service graph derivados via Tempo metrics-generator; métricas de negócio via Micrometer em `/actuator/metrics` e Prometheus; alertas via Alertmanager; 3 dashboards Grafana (Overview/Logs/Traces) com correlação cruzada logs↔traces↔métricas |
| Testes | JUnit 5, Mockito, AssertJ, Testcontainers (PostgreSQL + LocalStack), Awaitility |
| Qualidade | JaCoCo (cobertura ≥ 90%), PIT (mutation testing, ver [nota](#qualidade-e-cobertura)) |
| Build | Maven multi-módulo (Maven Wrapper incluso) |
| Orquestração local | Docker Compose (Postgres, LocalStack e as três aplicações, via Dockerfile multi-stage, com healthchecks) |
| CI | GitHub Actions (`mvn clean verify` a cada push/PR) |

## Estrutura do repositório

```
.
├── pom.xml                     # Aggregator Maven (BOM de Spring Boot/Spring Cloud AWS/MapStruct)
├── docker-compose.yaml         # PostgreSQL, LocalStack, as três aplicações e a stack de observabilidade
├── terraform/                   # Terraform que provisiona as filas SQS no LocalStack (payment-events + DLQ)
├── observability/               # Config da stack de observabilidade (OTel Collector, Tempo, Prometheus, Alertmanager, Loki, Promtail, Grafana)
├── .env.example                 # Template de variáveis de ambiente (copiar para .env)
├── shared-contracts/            # Contratos compartilhados (evento, enums, correlação)
├── outbox-api/                  # API produtora: grava pagamento + evento na mesma transação
│   └── Dockerfile               # Build multi-stage (Maven → JRE 25 Alpine)
├── outbox-relay/                 # Worker publicador: publica eventos pendentes no SQS
│   └── Dockerfile                # Build multi-stage (Maven → JRE 25 Alpine)
└── inbox-consumer/                # Worker consumidor: deduplica e "processa" eventos do SQS
    └── Dockerfile                 # Build multi-stage (Maven → JRE 25 Alpine)
```

## Como executar

### Pré-requisitos

- Java 25+
- Docker e Docker Compose
- Conta [LocalStack](https://app.localstack.cloud/) (para obter um `LOCALSTACK_AUTH_TOKEN`, necessário para o plano Pro usado pelo `docker-compose.yaml`; para testes automatizados os módulos usam a imagem *community*, sem necessidade de token)

### 1. Configurar variáveis de ambiente

```bash
cp .env.example .env
```

Edite o `.env` e informe seu `LOCALSTACK_AUTH_TOKEN`. As demais variáveis já vêm
com valores padrão adequados para desenvolvimento local. **O `.env` nunca deve
ser commitado** — ele já está listado no `.gitignore`.

### 2. Subir a infraestrutura local

```bash
docker compose up -d
```

Isso inicia o PostgreSQL (porta `5432`), o LocalStack com SQS (porta `4566`)
e a stack de observabilidade: OTel Collector, Jaeger (UI em `:16686`), Tempo
(`:3200`), Prometheus (`:9090`), Alertmanager (`:9093`), Loki (`:3100`) +
Promtail (coletando logs só dos containers deste projeto) e Grafana (`:3000`,
sem login — acesso anônimo Viewer habilitado, já com os dashboards
`Outbox Lab - Overview`/`- Logs`/`- Traces` e os alertas ativos visíveis
assim que as três aplicações começarem a gerar tráfego). Veja a seção
[Observabilidade](#observabilidade) para detalhes.

### 3. Provisionar as filas SQS via Terraform

As filas `payment-events` e `payment-events-dlq` não sobem mais sozinhas com
o LocalStack — são provisionadas via [`terraform/`](terraform):

```bash
cd terraform
terraform init
terraform apply
cd ..
```

Veja o [README do módulo](terraform/README.md) para detalhes e variáveis.

### 4. Compilar todos os módulos

```bash
./mvnw clean install
```

### 5. Executar as aplicações

Via Maven, para desenvolvimento local (perfil `local`, logs texto legível):

```bash
# outbox-api (porta 8081)
cd outbox-api
../mvnw spring-boot:run -Dspring-boot.run.profiles=local

# outbox-relay (porta 8082), em outro terminal
cd outbox-relay
../mvnw spring-boot:run

# inbox-consumer (porta 8083), em outro terminal
cd inbox-consumer
../mvnw spring-boot:run
```

Ou via Docker, usando os [Dockerfiles multi-stage](#containers-docker) de cada
serviço (perfil padrão, logs JSON/ECS) — sobe tudo de uma vez, incluindo
Postgres e LocalStack:

```bash
docker compose up -d --build
```

Consulte o README de cada módulo para variáveis de ambiente específicas.

### 6. Testar manualmente

```bash
curl -X POST http://localhost:8081/v1/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: minha-chave-001" \
  -H "X-Client-Id: client-manual" \
  -d '{
    "externalReference": "PAY-0001",
    "payerAccountId": "ACC-1001",
    "payeeAccountId": "ACC-2001",
    "amount": 150.75,
    "currency": "BRL",
    "description": "Pagamento de teste"
  }'
```

Repetir a mesma requisição (mesma `Idempotency-Key` e mesmo corpo) retorna a
resposta original sem duplicar nada; mudar o corpo mantendo a mesma chave
retorna `409 Conflict`. Em poucos segundos o `outbox-relay` publica o evento
correspondente na fila `payment-events`, e o `inbox-consumer` o consome e
grava em `tb_message_inbox` — visível consultando o banco diretamente ou via
`docker compose logs inbox-consumer`.

## Resiliência

`outbox-api` e `outbox-relay` usam o módulo nativo de resiliência do Spring
Framework 7
([`org.springframework.resilience`](https://docs.spring.io/spring-framework/reference/core/resilience.html)),
habilitado via `@EnableResilientMethods` — sem depender do Resilience4j. O
`inbox-consumer` não precisa de retry próprio: falhas de processamento
simplesmente deixam a mensagem sem confirmação, e o mecanismo de redelivery +
redrive nativo do SQS assume esse papel — ver
[Dead Letter Queue](#dead-letter-queue-dlq).

- **`outbox-relay`** — `OutboxSqsPublisher.send(...)` é anotado com `@Retryable`
  restrito a `SdkException` (falhas transitórias do cliente/serviço SQS —
  timeout, throttling, blip de rede): até 3 tentativas, backoff exponencial de
  200ms com multiplicador 2 e jitter de 50ms. Falhas de negócio (ex.: payload
  que não monta o envelope do evento) não são `SdkException` e propagam na
  primeira tentativa — quem trata falha persistente é o próprio backoff do
  outbox, via `OutboxPublisherService` (marca `FAILED` e recalcula
  `available_at`).
- **`outbox-api`** — `PaymentService.createPayment(...)` é anotado com
  `@ConcurrencyLimit(limitString = "${application.outbox.payment.concurrency-limit:50}")`,
  limitando a escrita concorrente de pagamentos por instância para não esgotar
  o pool de conexões do datasource sob pico de tráfego. O comportamento padrão
  é bloquear (não rejeitar) o excedente — com virtual threads habilitadas,
  bloquear é barato, então funciona como um throttle de backpressure.

`@Retryable`/`@ConcurrencyLimit` são implementados via proxy AOP (igual
`@Transactional`): só funcionam em chamadas que passam pelo bean gerenciado
pelo Spring, então uma chamada interna (self-invocation, `this.metodo(...)`
dentro da própria classe) não é interceptada e ignora a anotação.

## Logs estruturados e correlação

Os três serviços emitem logs em JSON (formato [ECS](https://www.elastic.co/guide/en/ecs/current/index.html),
via o suporte nativo de *structured logging* do Spring Boot) no perfil padrão,
e voltam a um formato texto legível (`%X{correlationId}` no console) no perfil
`local`. Configuração em `application.yaml`/`application-local.yaml` de cada
módulo, propriedade `logging.structured.format.console`.

Todo request HTTP em `outbox-api` passa por `CorrelationIdFilter`
(`web/api/filter`), que lê (ou gera, se ausente) o header `X-Correlation-Id`
enviado pelo cliente — propagando-o quando presente, criando um novo apenas
quando ausente — grava no MDC e o devolve na resposta. O mesmo `correlationId`
é propagado para o evento de outbox gerado por aquele request
(`CorrelationContext.newRoot(correlationId)`), o `outbox-relay` recoloca
`correlationId`/`causationId`/`outboxTraceId`/`outboxEventId` no MDC durante a
publicação de cada mensagem, e o `inbox-consumer` recoloca
`correlationId`/`causationId`/`outboxEventId` (extraídos do `OutboxEventEnvelope`
recebido) no MDC durante o processamento — então uma requisição pode ser rastreada de
ponta a ponta (API → outbox → SQS → inbox) filtrando os logs dos três serviços pelo
mesmo `correlationId`. `traceId`/`spanId` também aparecem no MDC de cada log, mas
esses vêm do Micrometer Tracing (ver [Observabilidade](#observabilidade)) —
identificam o span do OpenTelemetry ativo no momento do log, não o
`correlationId`/`outboxTraceId` de negócio:

```bash
docker compose logs outbox-api outbox-relay inbox-consumer --no-log-prefix \
  | jq -c 'select(.correlationId == "<id>")'
```

## Virtual Threads

`spring.threads.virtual.enabled=true` está ativo nos três serviços
(Tomcat do `outbox-api`, o executor de `@Scheduled` do `outbox-relay` e o
container de listeners SQS do `inbox-consumer` passam a rodar em virtual
threads do Java 25). É esse ganho de concorrência barata que torna o
`@ConcurrencyLimit` do `outbox-api` necessário — sem um limite de pool fixo de
threads, o throttle de escrita concorrente precisa ser explícito.

## Containers (Docker)

Cada aplicação tem um `Dockerfile` multi-stage próprio (`outbox-api/Dockerfile`,
`outbox-relay/Dockerfile`, `inbox-consumer/Dockerfile`), buildado a partir da
raiz do reactor Maven (o contexto de build precisa ser a raiz do lab, pois os
módulos dependem de `shared-contracts`). Como o reactor Maven agora lista
quatro módulos, cada Dockerfile copia o `pom.xml` de **todos** eles no estágio
`deps` (mesmo construindo só o seu próprio módulo com `-pl ... -am`) — sem
isso, a resolução do reactor falha por não encontrar um módulo declarado no
`pom.xml` raiz:

```bash
docker build -f outbox-api/Dockerfile -t outbox-api:local .
docker build -f outbox-relay/Dockerfile -t outbox-relay:local .
docker build -f inbox-consumer/Dockerfile -t inbox-consumer:local .
```

Estágios: `deps` (resolve dependências externas via `mvn dependency:go-offline`,
cacheável enquanto os `pom.xml` não mudam) → `build` (compila e empacota o jar
executável) → `runtime` (`eclipse-temurin:25-jre-alpine`, usuário não-root,
sem toolchain de build — só o jar). A imagem final roda com:

- `-XX:+UseCompactObjectHeaders` — [JEP 519](https://openjdk.org/jeps/519),
  estável desde o Java 25: reduz o cabeçalho de cada objeto de 12 para 8 bytes,
  diminuindo o footprint de heap sob a alta taxa de alocação concorrente que
  virtual threads permitem.
- `-XX:MaxRAMPercentage=75.0` — respeita o limite de memória do container
  (cgroups) em vez de um `-Xmx` fixo.
- `-XX:+ExitOnOutOfMemoryError` — falha rápido e deixa o orquestrador
  reiniciar o container em vez de continuar em estado degradado.

O `docker-compose.yaml` da raiz também sobe `outbox-api`, `outbox-relay` e
`inbox-consumer` a partir desses Dockerfiles (`docker compose up -d --build`),
já conectados ao Postgres e ao LocalStack do mesmo compose.

A execução `spring-boot:repackage` de cada módulo usa um `classifier` (`exec`)
dedicado no `pom.xml` raiz: sem ele, o repackage substitui o jar simples do
módulo pelo fat jar do Spring Boot como artefato principal, e o Failsafe passa
a resolver o classpath de `integration-test` através desse artefato
reempacotado (`BOOT-INF/classes/...`), causando `NoClassDefFoundError` em
todos os testes de integração.

Os três serviços no `docker-compose.yaml` têm `healthcheck` próprio (`wget
--spider` contra `/actuator/health`), então `docker compose ps` reflete se a
aplicação realmente subiu — não só se o container está rodando.

## Métricas e operação

Os três serviços expõem `/actuator/health`, `/actuator/info` e
`/actuator/metrics` (`management.endpoints.web.exposure.include`). Além das
métricas padrão do Spring Boot/Micrometer (JVM, HTTP, HikariCP), cada serviço
registra métricas de negócio próprias:

| Serviço | Métrica | O que mede |
|---|---|---|
| `outbox-api` | `payment.idempotency.outcome.total{outcome=fresh\|replayed\|conflicted}` | Contagem de pagamentos criados, respostas replayed e conflitos de idempotência. |
| `outbox-relay` | `outbox.publish.total{outcome=success\|failure}` | Contagem de publicações bem-sucedidas e falhas no SQS. |
| `outbox-relay` | `outbox.publish.batch` (timer) | Duração de cada ciclo de claim+publish do lote (via `Observation`, também vira um span de trace). |
| `outbox-relay` | `outbox.dead_letter.total` | Contagem de eventos que esgotaram `max-attempts` e foram enviados para a DLQ. |
| `outbox-relay` | `outbox.lag.seconds` | Idade (em segundos) do evento `PENDING`/`FAILED` mais antigo ainda não publicado — o principal indicador de saúde do outbox. |
| `inbox-consumer` | `inbox.process.total{outcome=processed\|duplicate}` | Contagem de eventos processados pela primeira vez vs. duplicados ignorados via `ON CONFLICT DO NOTHING`. |
| `inbox-consumer` | `inbox.process.latency` (timer) | Tempo entre `occurredAt` do evento (gerado no `outbox-api`) e o instante em que o `inbox-consumer` o persistiu — cobre outbox lag + tempo de entrega do SQS + processamento. |

`outbox-relay` também roda um `StuckLockRecoveryService` agendado
(`application.outbox.publisher.lock-recovery-interval`, padrão 30s) que
devolve para `PENDING` qualquer evento preso em `PROCESSING` além do
`lock-timeout` configurado — o cenário de uma instância do relay que
reivindicou um lote e morreu antes de publicar ou marcar o resultado.

O pool de conexões (HikariCP) tem tamanho explícito em vez de depender do
default (`outbox-api`: 20 conexões / `outbox-relay` e `inbox-consumer`: 10),
configurável via `DB_POOL_MAX_SIZE`/`DB_POOL_MIN_IDLE`. Vale notar que chamadas
JDBC bloqueantes podem "pinar" uma virtual thread à sua carrier thread
subjacente — o pool de conexões continua sendo o limite real de paralelismo
de acesso ao banco, independentemente de quantas virtual threads estejam
em voo.

## Dead Letter Queue (DLQ)

Existem duas DLQs de propósitos diferentes coexistindo na mesma fila
`payment-events-dlq` (provisionada via [`terraform/`](terraform)):

- **Redrive nativo do SQS** — configurado na `RedrivePolicy` da fila
  `payment-events` (`maxReceiveCount=5`), cobre a falha de um **consumidor**
  que recebe a mensagem da fila e falha repetidamente ao processá-la. Esse é
  exatamente o caminho exercitado pelo `inbox-consumer`: se
  `InboxMessageProcessorService.process(...)` lançar uma exceção (payload que
  o Jackson não consegue desserializar, banco indisponível durante o
  `INSERT`), o `@SqsListener` **não confirma** a mensagem — o SQS a torna
  visível de novo após o *visibility timeout*, e depois de 5 tentativas de
  entrega a move automaticamente para `payment-events-dlq`, sem nenhuma lógica
  de DLQ escrita à mão no `inbox-consumer` (é a `RedrivePolicy` da fila que faz
  o trabalho). Note que essa contagem de tentativas é por **mensagem SQS
  entregue**, não pelo `event_id` de negócio — se o mesmo evento já tiver sido
  gravado em `tb_message_inbox` por uma tentativa anterior, uma redelivery
  simplesmente cai no caminho de duplicado (`ON CONFLICT DO NOTHING`) e é
  confirmada com sucesso, sem consumir uma tentativa de redrive.
- **Envio explícito da aplicação** — o cenário que o `outbox-relay` produz.
  Quando um evento de outbox esgota `application.outbox.publisher.max-attempts`
  (padrão 5) sem nunca ter sido publicado com sucesso (ex.: payload JSONB
  corrompido que nunca vai desserializar, fila de destino inexistente), o
  `OutboxPublisherService` chama `OutboxSqsPublisher.sendToDeadLetter(...)`
  diretamente — publicando na `payment-events-dlq` **sem** depender do
  `SqsTemplate`/envelope de evento normal (que poderia falhar do mesmo jeito
  que a publicação original), com um payload plano que preserva o diagnóstico:

```json
{
  "eventId": "...", "aggregateType": "PAYMENT", "aggregateId": "...",
  "eventType": "PAYMENT_CREATED", "eventVersion": 1, "attempts": 5,
  "correlationId": "...", "causationId": "...", "traceId": "...",
  "failureReason": "Falha ao desserializar payload da mensagem de outbox",
  "rawPayload": "..."
}
```

Se o próprio envio para a DLQ falhar (ex.: SQS indisponível), a falha é
logada e **engolida** — o evento permanece `FAILED` na tabela de outbox
(disponível para replay manual), em vez de derrubar o ciclo de publicação do
lote inteiro. `outbox.dead_letter.total` conta quantos eventos passaram por
esse caminho.

## Observabilidade

Tracing distribuído (Micrometer Tracing + bridge OpenTelemetry, via
`spring-boot-starter-opentelemetry`) e métricas são exportados por OTLP
(`http://otel-collector:4318`) para um **OpenTelemetry Collector**
(`observability/otel-collector/config.yaml`), que faz fan-out para:

| Destino | Uso | UI |
|---|---|---|
| **Jaeger** | Backend de tracing (ingestão OTLP nativa) | http://localhost:16686 |
| **Tempo** | Backend de tracing alternativo (mesmo trace chega nos dois, para comparação) | via Grafana ou http://localhost:3200 |
| **Prometheus** | Scrape do endpoint `:8889/metrics` exportado pelo collector (não faz scrape direto das aplicações) — também avalia as regras de alerta em [`alert-rules.yml`](observability/prometheus/alert-rules.yml) | http://localhost:9090 |
| **Alertmanager** | Recebe os alertas disparados pelo Prometheus, agrupa e roteia por severidade | http://localhost:9093 |
| **Loki** | Armazena os logs coletados pelo Promtail (ver [Logs](#logs-loki)) | via Grafana ou http://localhost:3100 |
| **Grafana** | Datasources de Prometheus/Tempo/Jaeger/Loki/Alertmanager pré-provisionados, com 3 dashboards prontos (`Outbox Lab - Overview`, `- Logs`, `- Traces`) | http://localhost:3000 (acesso anônimo Viewer) |

Cada requisição HTTP em `outbox-api` e cada ciclo de `publishBatch()` no
`outbox-relay` (instrumentado via `Observation.createNotStarted(...)`) vira um
span exportado; a amostragem é 100% por padrão em desenvolvimento
(`management.tracing.sampling.probability`). Os timers de HTTP e do ciclo de
publicação exportam histogramas reais (`management.metrics.distribution.percentiles-histogram`),
o que permite calcular p50/p95/p99 com `histogram_quantile(...)` no Prometheus
— sem isso, o exporter OTLP só publicaria um único bucket `+Inf`, tornando
qualquer quantil inútil.

**Nota sobre o Spring Boot 4.1**: o caminho de propriedade do endpoint OTLP de
tracing mudou em relação ao Boot 3.x — não é mais `management.otlp.tracing.endpoint`,
e sim `management.opentelemetry.tracing.export.otlp.endpoint` (métricas
continuam em `management.otlp.metrics.export.url`, sem o prefixo
`opentelemetry`). As três aplicações já usam o caminho correto; vale atenção
se compararem com exemplos baseados em versões anteriores do Spring Boot.

**Nota sobre nomes de métrica**: o exporter OTLP do Micrometer usa a unidade
base de cada timer no nome da métrica — os timers HTTP e do outbox viram
`http_server_requests_milliseconds_*`/`outbox_publish_batch_milliseconds_*`
(milissegundos), não `_seconds_*` como no exporter Prometheus direto do
Micrometer. Além disso, como o Prometheus faz scrape do **collector**
(job `otel-collector`) e não das aplicações diretamente, a label `job` de
cada métrica (com o nome do serviço, ex. `outbox-api`) chega renomeada para
`exported_job` — é essa label que as queries usam para separar métricas por
serviço.

### Alertas (Alertmanager)

As regras ficam em [`observability/prometheus/alert-rules.yml`](observability/prometheus/alert-rules.yml)
e são avaliadas pelo próprio Prometheus, que envia o resultado ao Alertmanager
([`observability/alertmanager/alertmanager.yml`](observability/alertmanager/alertmanager.yml)):

| Alerta | Severidade | Dispara quando |
|---|---|---|
| `OutboxLagHigh` | warning | `outbox_lag_seconds > 60` por 2m |
| `OutboxLagCritical` | critical | `outbox_lag_seconds > 300` por 1m |
| `OutboxPublishFailureRateHigh` | warning | > 10% das publicações falhando por 5m |
| `OutboxDeadLetterEventsDetected` | critical | qualquer evento enviado à DLQ nos últimos 15m |
| `PaymentIdempotencyConflictRateHigh` | warning | > 5% de conflitos de idempotência por 5m |
| `HttpServerErrorRateHigh` | critical | > 5% de respostas 5xx em `/v1/payments` por 5m |
| `HttpLatencyP95High` | warning | p95 de `/v1/payments` acima de 1s por 5m |
| `InboxDuplicateRateHigh` | warning | > 20% dos eventos recebidos pelo `inbox-consumer` já eram duplicados por 5m |
| `InboxProcessingLatencyP95High` | warning | p95 de `inbox.process.latency` acima de 60s por 5m |
| `HikariConnectionPoolNearExhaustion` | warning | > 90% do pool HikariCP em uso por 5m |

O Alertmanager agrupa por `alertname`/`service` e roteia por `severity`
(`critical` tem `repeat_interval` mais curto que o padrão), com uma regra de
inibição que suprime o `warning` equivalente quando o `critical` da mesma
`alertname`/`service` já está disparado. **Nenhum receiver de notificação real
está configurado** (Slack/e-mail/PagerDuty exigiriam credenciais que este
laboratório não tem) — os alertas ficam visíveis no Alertmanager e no Grafana
(painel "Alertas ativos", que lê o datasource Alertmanager), mas não são
entregues a ninguém; para produção, adicione um `*_configs` ao receiver
desejado em `alertmanager.yml`.

Não existe hoje um alerta de "serviço fora do ar": como o Prometheus faz
scrape apenas do OTel Collector (não de cada aplicação individualmente), a
métrica padrão `up` não diferencia `outbox-api` de `outbox-relay`/`inbox-consumer`
— a detecção de indisponibilidade de cada serviço é feita pelo `healthcheck` do
`docker-compose.yaml` (`/actuator/health`), não por uma regra do Prometheus.

### Logs (Loki)

O **Promtail** (`observability/promtail/promtail.yaml`) descobre os
containers do próprio projeto via Docker service discovery, **filtrado pela
label `com.docker.compose.project`** — sem esse filtro, ele leria os logs de
*qualquer* container rodando no mesmo Docker daemon, inclusive de outros
projetos não relacionados na mesma máquina. Ele extrai o campo `log.level` do
JSON (ECS) de cada linha como label `level` (baixa cardinalidade: `DEBUG`
/`INFO`/`WARN`/`ERROR`), junto com o `service` do compose — mas **não**
indexa `correlationId`/`traceId` como labels (alta cardinalidade explodiria o
índice do Loki); esses campos continuam disponíveis no corpo JSON da linha,
filtráveis em tempo de consulta via LogQL `| json`.

O dashboard `Outbox Lab - Logs` tem três variáveis no topo — `service`,
`level` e `correlationId` (regex) — que alimentam a query principal:

```logql
{service=~"${service:regex}"} | json | level=~"${level:regex}" | correlationId=~"$correlationId"
```

Esse é o sucessor do antigo fluxo `docker compose logs | jq` documentado em
[Logs estruturados e correlação](#logs-estruturados-e-correlação): em vez de
grepar o stdout localmente, o mesmo filtro por `correlationId` acontece no
Grafana, com histórico e sem precisar dos containers rodando naquele momento
exato. O comando `jq` continua funcionando como alternativa rápida via CLI.

### Traces e Service Graph

O dashboard `Outbox Lab - Traces` tem três seções:

- **Busca de traces (TraceQL)** — tabela dos traces recentes de ambos os
  serviços (query `{}`, editável para qualquer filtro TraceQL), com link
  direto para a timeline completa de spans de cada trace.
- **RED metrics derivadas de spans** — Tempo roda um **metrics-generator**
  (`processors: [service-graphs, span-metrics]` em `observability/tempo/tempo.yaml`)
  que converte spans em métricas Prometheus (`traces_spanmetrics_calls_total`,
  `traces_spanmetrics_latency_bucket`, `traces_service_graph_request_total`)
  via `remote_write` — o Prometheus precisa do flag `--web.enable-remote-write-receiver`
  para aceitar essa escrita (já configurado no `docker-compose.yaml`). Isso dá
  taxa de chamadas, taxa de erro e latência p95 **por operação, derivadas
  automaticamente dos spans**, sem precisar instrumentar métricas de negócio
  equivalentes à mão.
- **Service Graph** — grafo de serviços (painel `nodeGraph`), também derivado
  do metrics-generator. **Limitação importante**: `outbox-api`, `outbox-relay`
  e `inbox-consumer` não trocam chamadas traçadas entre si — comunicam-se via
  Postgres (tabela de outbox) e via SQS, nenhum desses caminhos instrumentado
  como chamada RPC — então o grafo mostra os três como pontos de entrada
  independentes (`user → outbox-api`, `user → outbox-relay`,
  `user → inbox-consumer`), não como uma cadeia conectada ponta a ponta.

### Correlação entre logs, traces e métricas

As datasources vêm pré-ligadas para navegação cruzada dentro do Grafana:

- **Tempo → Loki**: abrir um trace e clicar em "Logs for this span" busca no
  Loki por `{service=~".+"} | json | traceId=\`<traceId do span>\`` (configurado
  via `tracesToLogsV2` em `datasources.yaml`).
- **Loki → Tempo**: qualquer linha de log com um campo `"traceId":"..."` no
  corpo JSON vira um link clicável ("TraceID") que abre aquele trace no Tempo
  (`derivedFields`).
- **Prometheus → Tempo (exemplars)**: o Prometheus roda com
  `--enable-feature=exemplar-storage` e o datasource está configurado para
  linkar exemplars com label `trace_id` ao Tempo. Na prática, se o pipeline
  OTLP→collector→Prometheus não propagar exemplars de ponta a ponta, essa
  ligação simplesmente não aparece nos gráficos — é uma tentativa de
  correlação "best effort", não uma garantia testada exaustivamente.

Vale notar que `traceId`/`spanId` (OpenTelemetry, por serviço, por span) e
`correlationId` (de negócio, atravessa `outbox-api` → `outbox-relay` →
`inbox-consumer`) são conceitos diferentes — ver
[Logs estruturados e correlação](#logs-estruturados-e-correlação).
O link Tempo→Loki navega dentro de UM trace (um hop); para seguir uma
requisição de ponta a ponta pelos três serviços, o filtro por `correlationId`
no dashboard de Logs é o caminho certo.

## Testes

Cada módulo combina testes unitários (JUnit 5 + Mockito, executados pelo
Surefire na fase `test`) com testes de integração (`*IT`, executados pelo
Failsafe nas fases `integration-test`/`verify`) que sobem containers reais via
Testcontainers — Postgres em todos os módulos, e LocalStack (imagem
*community*) no `outbox-relay` e no `inbox-consumer` para validar a publicação
e o consumo reais no SQS, respectivamente:

```bash
./mvnw clean verify
```

## Qualidade e cobertura

- **JaCoCo** — cobertura de linha combinando testes unitários e de integração
  (via `merge` dos `.exec` de Surefire/Failsafe), com gate de **90% mínimo**
  aplicado em `mvn verify` em todos os módulos (`Application.java` e mappers
  gerados pelo MapStruct são excluídos da contagem). Cobertura de linha atual:
  `shared-contracts` 100%, `outbox-api` 100%, `outbox-relay` 100%,
  `inbox-consumer` 100%.
- **PIT (mutation testing)** — configurado com `mutationThreshold=90` em todos
  os módulos, mas **não** vinculado ao ciclo de vida padrão do Maven (roda sob
  demanda via `mvn org.pitest:pitest-maven:mutationCoverage`). No momento, a
  versão mais recente do PIT (1.19.1) ainda não lê bytecode Java 25
  (`Unsupported class file major version 69`) — a configuração fica pronta
  para quando o PIT publicar suporte à versão.

## Status do projeto

**Fase 1 concluída** — API, publisher, consumidor de inbox, contratos
compartilhados e suíte de testes implementados e verificados end-to-end
(incluindo publicação e consumo reais no SQS via LocalStack). Progresso:

- [x] Modelagem do schema (idempotência, pagamentos, outbox) via Flyway
- [x] Infraestrutura local (Docker Compose: PostgreSQL + LocalStack/SQS, filas provisionadas)
- [x] Reestruturação multi-módulo Maven + módulo `shared-contracts`
- [x] `outbox-api`: idempotência à prova de concorrência (savepoint + poll de conflito), REST, mapeamento via MapStruct, RFC 9457
- [x] `outbox-relay`: worker de polling, publicação no SQS, retry com backoff exponencial + jitter
- [x] Suíte de testes (unitários + integração, Testcontainers Postgres/LocalStack)
- [x] JaCoCo com gate de cobertura ≥ 90%; PIT configurado (aguardando suporte a Java 25)
- [x] Verificação manual end-to-end (API → outbox → relay → SQS)
- [x] Resiliência nativa do Spring Framework (`@Retryable` no publisher SQS, `@ConcurrencyLimit` na criação de pagamentos)
- [x] Logs estruturados (JSON/ECS) com correlation-id/span-id propagados via MDC entre `outbox-api`, `outbox-relay` e `inbox-consumer`
- [x] Virtual threads do Java 25 habilitadas nos três serviços
- [x] Dockerfiles multi-stage (Java 25, `UseCompactObjectHeaders`) e `docker-compose` buildando as três aplicações
- [x] Healthchecks de `outbox-api`/`outbox-relay`/`inbox-consumer` no `docker-compose.yaml` via `/actuator/health`
- [x] Métricas de negócio (lag do outbox, contadores de publicação e de outcome de idempotência) expostas em `/actuator/metrics`
- [x] Pool de conexões (HikariCP) dimensionado explicitamente em vez de depender do default
- [x] Job de recuperação de locks presos (`locked_at`/`lock-timeout`) — mensagens de uma instância do relay que morreu em `PROCESSING` voltam para `PENDING`
- [x] Teste de múltiplos publishers concorrentes (mesma tabela, chamadas simultâneas nunca publicam a mesma linha duas vezes)
- [x] CI (GitHub Actions) rodando `mvn clean verify` a cada push/PR
- [x] Tracing distribuído (Micrometer Tracing + OpenTelemetry) exportado via OTLP para Jaeger e Tempo através de um OTel Collector
- [x] Métricas exportadas via OTLP para Prometheus, com histogramas reais (p50/p95/p99) e dashboard Grafana profissional (alertas, SLIs, golden signals, infraestrutura)
- [x] Alertmanager com regras de alerta cobrindo lag do outbox, falhas de publicação, DLQ, conflitos de idempotência, erros/latência HTTP e saturação do pool de conexões
- [x] Agregação de logs (Loki + Promtail, escopado aos containers do projeto) com dashboard dedicado (filtros por serviço/nível/correlationId)
- [x] Dashboard de traces com busca TraceQL, RED metrics e service graph derivados automaticamente via Tempo metrics-generator
- [x] Correlação cruzada entre logs, traces e métricas (Tempo↔Loki via traceId, exemplars Prometheus↔Tempo best-effort)
- [x] Dead Letter Queue de aplicação para eventos de outbox que esgotam `max-attempts`, com payload de diagnóstico próprio
- [x] `inbox-consumer`: consumo via `@SqsListener`, deduplicação por `event_id` com `INSERT ... ON CONFLICT DO NOTHING` (sem `SELECT` prévio, sem janela de corrida)
- [x] Redrive nativo do SQS para `payment-events-dlq` (`maxReceiveCount=5`) agora exercitado de fato por um consumidor real
- [x] Métricas e alertas próprios do `inbox-consumer` (`inbox.process.total`, `inbox.process.latency`, `InboxDuplicateRateHigh`, `InboxProcessingLatencyP95High`)
- [x] Migration/tabela de histórico do Flyway isoladas por serviço (`flyway_schema_history_inbox`) para dois serviços independentes compartilharem o mesmo banco `payments` sem conflito de versionamento

**Fase 2 (planejada)**:

- [ ] Testes de falha do SQS (throttling, indisponibilidade do broker) e de reprocessamento em massa a partir da DLQ
- [ ] `scripts/test-local.sh`, ADRs e polimento final do README

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](../LICENSE) para mais detalhes.

## Autor

**Wesley Santos** — [github.com/wesleyosantos91](https://github.com/wesleyosantos91)

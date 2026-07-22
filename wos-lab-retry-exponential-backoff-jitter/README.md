# Retry com Exponential Backoff e Jitter

[![CI](https://github.com/wesleyosantos91/wos-lab-system-designer/actions/workflows/retry-lab-ci.yml/badge.svg)](https://github.com/wesleyosantos91/wos-lab-system-designer/actions/workflows/retry-lab-ci.yml)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](../LICENSE)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Coverage](https://img.shields.io/badge/coverage-%E2%89%A590%25-brightgreen.svg)](#qualidade-e-cobertura)

Laboratório prático que demonstra **retry com backoff exponencial e jitter**
usando o módulo nativo de resiliência do Spring Framework 7
([`org.springframework.resilience`](https://docs.spring.io/spring-framework/reference/core/resilience.html)),
simulando a chamada a um **gateway de pagamento externo instável** — um caso
real e recorrente em integrações de pagamento, antifraude ou qualquer
parceiro B2B fora do seu controle.

Este repositório faz parte da série **[wos-lab](https://github.com/wesleyosantos91)**,
um hub de laboratórios de arquitetura de software, System Design e Design
Patterns focado em resolver desafios reais de sistemas distribuídos e
cloud-native.

## Problema

Chamadas síncronas a um serviço externo instável (timeout, indisponibilidade
momentânea, sobrecarga) falham de forma intermitente e transitória — tentar
de novo, alguns instantes depois, costuma resolver. Mas retry ingênuo tem dois
riscos:

- **Retry imediato e sem limite** pode transformar uma instabilidade momentânea
  do parceiro em uma avalanche de requisições sobre um serviço que já está com
  dificuldade de responder (efeito manada), piorando a própria indisponibilidade
  que o retry tentava contornar.
- **Backoff exponencial sem jitter** espaça as tentativas corretamente, mas se
  múltiplas instâncias do seu serviço começarem a falhar no mesmo instante
  (ex.: o gateway caiu quando todas estavam processando), elas re-tentam todas
  juntas nos mesmos instantes (200ms, 400ms, 800ms...) — sincronizadas,
  continuam martelando o parceiro em rajadas coordenadas em vez de espalhadas.

## Solução

`payment-client` chama `payment-gateway-simulator` através de
`PaymentGatewayClient.charge(...)`, anotado com `@Retryable`:

```java
@Retryable(includes = PaymentGatewayException.class, maxRetries = 4, delay = 200, multiplier = 2, jitter = 100, maxDelay = 3000)
public ChargeResult charge(String chargeId, BigDecimal amount) { ... }
```

- **`includes = PaymentGatewayException.class`** — só re-tenta a exceção de
  negócio que sinaliza falha do gateway (4xx/5xx HTTP ou host inacessível,
  traduzidos para `PaymentGatewayException` dentro do próprio client); qualquer
  outra exceção (ex.: bug de serialização) propaga na primeira tentativa.
- **`maxRetries = 4`** — até 5 tentativas no total (a chamada original + 4
  retries) antes de desistir e propagar a exceção.
- **`delay = 200`, `multiplier = 2`, `maxDelay = 3000`** — backoff exponencial:
  200ms, 400ms, 800ms, 1600ms (o próximo já seria 3200ms, mas é limitado a
  3000ms pelo `maxDelay`).
- **`jitter = 100`** — cada espera recebe uma variação aleatória de até 100ms
  somada ao valor calculado, dessincronizando instâncias que começaram a
  falhar no mesmo instante — sem isso, todas re-tentariam exatamente nos
  mesmos instantes.

`@Retryable` é implementado via proxy AOP (igual `@Transactional`): só
funciona em chamadas que passam pelo bean gerenciado pelo Spring — uma
chamada interna (self-invocation, `this.charge(...)` dentro da própria
classe) não seria interceptada e ignoraria a anotação.

Quando as tentativas se esgotam, `PaymentGatewayException` propaga até
`GlobalExceptionHandler`, que responde `503 Service Unavailable` ao cliente
final — sem qualquer lógica de retry manual (contadores, loops, `Thread.sleep`)
espalhada pelo código de negócio.

## Arquitetura

```mermaid
flowchart LR
    Client["Cliente"] -->|"POST /v1/payments"| PC["payment-client"]
    PC -->|"@Retryable\nbackoff exponencial + jitter"| PGS["payment-gateway-simulator"]
    PGS -->|"200 OK (aprovado)\nou 503 (falha simulada)"| PC
    PC -->|"200 OK ou 503\napós esgotar tentativas"| Client
```

`payment-gateway-simulator` simula a instabilidade de forma **determinística**:
cada `chargeId` pode ter um número configurável de falhas (`failFirstAttempts`)
antes de aprovar — sem depender de aleatoriedade, o que torna a demonstração e
os testes automatizados reprodutíveis.

| Componente | Responsabilidade |
|---|---|
| [`payment-client`](payment-client) | Recebe `POST /v1/payments` e chama o gateway com retry declarativo (`@Retryable`, backoff exponencial + jitter); traduz o esgotamento das tentativas em `503 Service Unavailable`. |
| [`payment-gateway-simulator`](payment-gateway-simulator) | Simula o parceiro externo instável: aprova ou falha uma cobrança de forma determinística conforme o fault configurado para aquele `chargeId`. |

## Estrutura do repositório

```
.
├── pom.xml                          # Aggregator Maven
├── docker-compose.yaml              # payment-gateway-simulator + payment-client
├── payment-gateway-simulator/       # Simula o gateway de pagamento instável
│   └── Dockerfile
└── payment-client/                  # Chama o gateway com retry declarativo
    └── Dockerfile
```

## Como executar

### Pré-requisitos

- Java 25+
- Docker e Docker Compose

### 1. Subir os serviços

```bash
docker compose up -d --build
```

Isso inicia o `payment-gateway-simulator` (porta `9091`) e o `payment-client`
(porta `9092`, aguardando o simulador ficar saudável via healthcheck).

### 2. Compilar e rodar os testes

```bash
./mvnw clean verify
```

### 3. Demonstrar o cenário: falha algumas vezes, depois aprova

Configure o gateway para falhar as 2 primeiras tentativas de uma cobrança:

```bash
curl -X PUT http://localhost:9091/v1/charges/charge-demo-1/fault \
  -H "Content-Type: application/json" \
  -d '{"failFirstAttempts": 2}'
```

Dispare o pagamento pelo `payment-client` — ele vai re-tentar automaticamente
e retornar sucesso assim que o gateway aprovar:

```bash
curl -X POST http://localhost:9092/v1/payments \
  -H "Content-Type: application/json" \
  -d '{"chargeId": "charge-demo-1", "amount": 150.75}'
```

```json
{"chargeId":"charge-demo-1","status":"APPROVED","attempt":3}
```

Acompanhe os retries e o backoff em tempo real:

```bash
docker compose logs payment-client -f
```

### 4. Demonstrar o cenário: gateway nunca se recupera

Configure uma falha maior que o número de tentativas do client (5 no total):

```bash
curl -X PUT http://localhost:9091/v1/charges/charge-demo-2/fault \
  -H "Content-Type: application/json" \
  -d '{"failFirstAttempts": 99}'

curl -i -X POST http://localhost:9092/v1/payments \
  -H "Content-Type: application/json" \
  -d '{"chargeId": "charge-demo-2", "amount": 150.75}'
```

```
HTTP/1.1 503 Service Unavailable
...
{"title":"Gateway de pagamento indisponível", "status":503, ...}
```

### 5. Resetar um cenário

```bash
curl -X DELETE http://localhost:9091/v1/charges/charge-demo-1
```

## Qualidade e cobertura

Testes unitários (JUnit 5, Mockito, AssertJ) cobrem a lógica de simulação de
falhas (`ChargeAttemptTracker`), o comportamento de retry/backoff do
`PaymentGatewayClient` (via `MockRestServiceServer`, verificando o número
exato de tentativas HTTP em cada cenário) e a camada web de ambos os
serviços. Cobertura de linha mínima de 90% (JaCoCo) e mutation testing (PIT,
limiar de 90%) aplicados via o aggregator Maven.

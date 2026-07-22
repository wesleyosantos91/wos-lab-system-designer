# payment-client

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Status](https://img.shields.io/badge/status-implementado-brightgreen.svg)](#status)

Serviço cliente do laboratório [Retry com Exponential Backoff e Jitter](../README.md).
Chama o [`payment-gateway-simulator`](../payment-gateway-simulator) para
processar um pagamento e aplica retry declarativo com backoff exponencial e
jitter quando o gateway responde com falha transitória.

## Responsabilidades

- Expor `POST /v1/payments`, recebendo `chargeId` e `amount` e repassando a
  cobrança ao gateway de pagamento.
- `PaymentGatewayClient.charge(...)` chama o gateway via `RestClient` e é
  anotado com `@Retryable` (Spring Framework Resilience) — ver
  [Resiliência](#resiliência) no README principal.
- Traduzir qualquer falha de comunicação com o gateway (resposta HTTP não
  2xx, ou host inacessível) em `PaymentGatewayException`, o único tipo que
  o `@Retryable` re-tenta — exceções de outra natureza propagam na primeira
  tentativa.
- Quando as tentativas se esgotam, `GlobalExceptionHandler` traduz
  `PaymentGatewayException` em `503 Service Unavailable` (`ProblemDetail`)
  para o cliente final, sem qualquer lógica de retry manual no código de
  negócio.

## Estrutura de pacotes

```
io.github.wesleyosantos91/
├── Application.java
├── web/api/{v1,request,response,exception}  # PaymentController, PaymentRequest, PaymentResponse, GlobalExceptionHandler
├── application/service                        # PaymentService
├── domain/exception                            # PaymentGatewayException
├── gateway/http                                # PaymentGatewayClient (@Retryable), ChargeRequest/ChargeResult (DTOs do gateway)
└── infrastructure/config                        # GatewayProperties, RestClientConfig, ResilienceConfig (@EnableResilientMethods)
```

## Configuração

| Variável | Padrão | Descrição |
|---|---|---|
| `server.port` | `9092` | Porta HTTP do serviço. |
| `GATEWAY_URL` (`application.gateway.base-url`) | `http://localhost:9091` | URL base do `payment-gateway-simulator`. |
| `spring.threads.virtual.enabled` | `true` | O servidor web roda em virtual threads do Java 25. |
| `logging.structured.format.console` | `ecs` | Formato JSON estruturado dos logs. |
| `logging.level.org.springframework.resilience` | `DEBUG` | Torna visível, no log, cada tentativa e o delay de backoff calculado pelo `@Retryable`. |

Os valores padrão já são compatíveis com a infraestrutura provisionada pelo
[`docker-compose.yaml`](../docker-compose.yaml) da raiz do laboratório.

## Como executar

```bash
GATEWAY_URL=http://localhost:9091 ./mvnw spring-boot:run
```

A aplicação sobe na porta `9092`. É necessário que o
[`payment-gateway-simulator`](../payment-gateway-simulator) já esteja no ar.

Alternativamente, via Docker (`Dockerfile` multi-stage, build a partir da
raiz do reactor):

```bash
docker build -f Dockerfile -t payment-client:local ..
```

Veja os cenários de demonstração completos (falha algumas vezes e depois
aprova, ou nunca se recupera) no [README principal](../README.md#como-executar).

## Testes

```bash
./mvnw clean verify
```

- **`PaymentGatewayClientRetryTest`**: usa `MockRestServiceServer` (sem
  depender do `payment-gateway-simulator` real) para verificar o número
  exato de tentativas HTTP em cada cenário — falha 2 vezes e aprova na 3ª,
  esgota as 5 tentativas quando o gateway nunca se recupera, e traduz uma
  falha de conexão real (porta fechada) em `PaymentGatewayException`.
- **`PaymentServiceTest`**: delega ao `PaymentGatewayClient` (mockado) e
  propaga `PaymentGatewayException` sem tratá-la.
- **`PaymentControllerTest`** (`@SpringBootTest` + `MockMvc`, `PaymentGatewayClient`
  mockado): sucesso mapeado corretamente, `503` com o `ProblemDetail` esperado
  quando o gateway mockado lança `PaymentGatewayException`, e `400` para
  payload inválido.

Cobertura de linha e branch (JaCoCo) atual: **100%**, com gate de 90%
mínimo aplicado no `mvn verify`. Detalhes do setup de qualidade no
[README principal](../README.md#qualidade-e-cobertura).

## Status

Implementado e verificado end-to-end: build via Docker Compose, healthcheck
e ambos os cenários de demonstração (aprovação após retries e esgotamento
de tentativas, com o backoff exponencial e o jitter visíveis nos logs)
executados manualmente contra os containers reais.

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](../../LICENSE) para mais detalhes.

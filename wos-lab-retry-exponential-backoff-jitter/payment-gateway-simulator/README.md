# payment-gateway-simulator

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Status](https://img.shields.io/badge/status-implementado-brightgreen.svg)](#status)

Simulador de gateway de pagamento instável do laboratório
[Retry com Exponential Backoff e Jitter](../README.md). Representa o
parceiro externo (gateway de pagamento, antifraude, qualquer integração
B2B fora do seu controle) contra o qual o [`payment-client`](../payment-client)
aplica retry declarativo.

## Responsabilidades

- Expor `POST /v1/charges/{chargeId}` simulando uma cobrança: aprova
  (`200 OK`) ou falha (`503 Service Unavailable`) conforme o fault
  configurado para aquele `chargeId`.
- Expor `PUT /v1/charges/{chargeId}/fault` para configurar, por `chargeId`,
  quantas das primeiras tentativas devem falhar (`failFirstAttempts`) antes
  de aprovar — a falha é **determinística**, não aleatória, para que a
  demonstração e os testes automatizados sejam reprodutíveis.
- Expor `DELETE /v1/charges/{chargeId}` para resetar o fault configurado e o
  contador de tentativas de um `chargeId`, permitindo repetir um cenário do
  zero.
- Contar tentativas por `chargeId` (`ChargeAttemptTracker`, em memória) e
  comparar contra o fault configurado a cada chamada de `charge(...)` para
  decidir aprovar ou falhar.

## Estrutura de pacotes

```
io.github.wesleyosantos91/
├── Application.java
├── web/api/{v1,request,response}   # ChargeController, ChargeRequest, FaultConfigRequest, ChargeResult
└── application/service              # ChargeAttemptTracker
```

`payment-gateway-simulator` não persiste nada em banco — todo o estado
(fault configurado e contagem de tentativas) vive em memória e é reiniciado
junto com a aplicação.

## Configuração

| Variável | Padrão | Descrição |
|---|---|---|
| `server.port` | `9091` | Porta HTTP do serviço. |
| `spring.threads.virtual.enabled` | `true` | O servidor web roda em virtual threads do Java 25. |
| `logging.structured.format.console` | `ecs` | Formato JSON estruturado dos logs. |

## Como executar

```bash
./mvnw spring-boot:run
```

A aplicação sobe na porta `9091`.

Alternativamente, via Docker (`Dockerfile` multi-stage, build a partir da
raiz do reactor):

```bash
docker build -f Dockerfile -t payment-gateway-simulator:local ..
```

Veja os cenários de demonstração completos (falha algumas vezes e depois
aprova, ou nunca se recupera) no [README principal](../README.md#como-executar).

## Testes

```bash
./mvnw clean verify
```

- **`ChargeAttemptTrackerTest`**: sem fault configurado nunca falha, falha
  enquanto a tentativa está dentro do fault configurado e aprova a partir da
  tentativa seguinte, contagem independente por `chargeId`, e reset limpa
  tanto o fault quanto o contador.
- **`ChargeControllerTest`** (`@SpringBootTest` + `MockMvc`): aprova sem
  fault configurado, falha as tentativas configuradas e aprova na correta,
  rejeita `amount` não positivo (`400`), e o reset realmente reinicia a
  contagem.

Cobertura de linha e branch (JaCoCo) atual: **100%**, com gate de 90%
mínimo aplicado no `mvn verify`. Detalhes do setup de qualidade no
[README principal](../README.md#qualidade-e-cobertura).

## Status

Implementado e verificado end-to-end: build via Docker Compose, healthcheck
e ambos os cenários de demonstração (aprovação após retries e esgotamento
de tentativas) executados manualmente contra os containers reais.

## Licença

Distribuído sob a licença Apache 2.0. Veja [LICENSE](../../LICENSE) para mais detalhes.

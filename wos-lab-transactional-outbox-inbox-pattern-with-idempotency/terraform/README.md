# Terraform — provisionamento das filas SQS no LocalStack

Provisiona a fila `payment-events` e a DLQ `payment-events-dlq` (com
`redrive_policy`, `maxReceiveCount = 5`) no LocalStack, substituindo o antigo
script `localstack/init/01-create-queues.sh`.

## Pré-requisitos

- [Terraform](https://developer.hashicorp.com/terraform/install) >= 1.9
- LocalStack já em execução (`docker compose up -d localstack`, a partir da
  raiz do módulo)

## Uso

```bash
cd terraform
terraform init
terraform apply
```

As variáveis já têm valores padrão coerentes com o `docker-compose.yaml`
deste laboratório (endpoint `http://localhost:4566`, região `us-east-1`).
Para sobrescrever, use `-var` ou um arquivo `*.tfvars`:

```bash
terraform apply -var="max_receive_count=3"
```

Para remover as filas:

```bash
terraform destroy
```

## Verificando os recursos criados

```bash
aws --endpoint-url=http://localhost:4566 sqs list-queues
```

## Arquivos

| Arquivo | Conteúdo |
|---|---|
| `versions.tf` | Constraints do Terraform e do provider AWS |
| `provider.tf` | Provider `aws` apontando para o endpoint do LocalStack |
| `variables.tf` | Região, endpoint, nomes das filas e `max_receive_count` |
| `main.tf` | Recursos `aws_sqs_queue` (fila principal + DLQ com redrive policy) |
| `outputs.tf` | URLs e ARNs das filas criadas |

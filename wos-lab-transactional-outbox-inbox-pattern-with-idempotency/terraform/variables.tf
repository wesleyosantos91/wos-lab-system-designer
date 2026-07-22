variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "localstack_endpoint" {
  type    = string
  default = "http://localhost:4566"
}

variable "queue_name" {
  type    = string
  default = "payment-events"
}

variable "dlq_name" {
  type    = string
  default = "payment-events-dlq"
}

variable "max_receive_count" {
  type    = number
  default = 5
}

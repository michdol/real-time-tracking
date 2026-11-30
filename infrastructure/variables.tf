variable "aws_region" {
  description = "AWS region to deploy resources into"
  type        = string
  default     = "eu-central-1"
}

variable "environment" {
  description = "Deployment environment (e.g., dev, prod)"
  type        = string
  default     = "dev"
}

variable "table_name" {
  description = "Name of the DynamoDB table"
  type        = string
  default     = "fluent-flow-entities"
}

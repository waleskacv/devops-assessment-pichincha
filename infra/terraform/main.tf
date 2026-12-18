terraform {
  required_version = ">= 1.5.0"
  required_providers {
    kubernetes = {
      source  = "hashicorp/kubernetes"
      version = "~> 2.30"
    }
  }
}

variable "kubeconfig_path" {
  description = "Ruta al archivo kubeconfig del clúster objetivo"
  type        = string
  default     = "~/.kube/config"
}

variable "app_image" {
  description = "Imagen Docker del microservicio (tag o SHA)"
  type        = string
  default     = "ghcr.io/waleskacv/devops-microservice:latest"
}

variable "api_key" {
  description = "Valor de X-Parse-REST-API-Key (inyectar por TF_VAR_api_key)"
  type        = string
  sensitive   = true
}

variable "jwt_secret" {
  description = "Secreto HS256 para validar X-JWT-KWY (inyectar por TF_VAR_jwt_secret)"
  type        = string
  sensitive   = true
}

provider "kubernetes" {
  config_path = var.kubeconfig_path
}

resource "kubernetes_namespace" "devops" {
  metadata {
    name = "devops-pichincha"
  }
}

resource "kubernetes_secret" "apim_secrets" {
  metadata {
    name      = "devops-apim-secrets"
    namespace = kubernetes_namespace.devops.metadata[0].name
  }
  data = {
    PARSE_REST_API_KEY = var.api_key
    JWT_HS256_SECRET   = var.jwt_secret
  }
  type = "Opaque"
}
# DevOps Technical Assessment - Banco Pichincha

Repositorio público con la implementación del microservicio `/DevOps`, infraestructura como código (IaC), contenedorización y pipeline CI/CD como código.

## Estructura del repositorio

```text
devops-assessment-pichincha/
├── .github/workflows/
│   └── ci-cd.yml        # Pipeline CI/CD como código (build, test, JaCoCo, análisis estático y deploy)
├── app/                 # Microservicio (Java 21 + Spring Boot + Gradle, TDD, Dockerfile)
├── infra/               # Infraestructura como código (IaC), Kubernetes/Helm y API Manager
├── docs/                # Diagrama de arquitectura, estrategia de JWT y evidencias
├── .gitignore
├── .editorconfig
└── README.md
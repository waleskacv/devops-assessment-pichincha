# DevOps Technical Assessment - Banco Pichincha

Repositorio público con la implementación del microservicio REST `/DevOps`, infraestructura como código (IaC), contenedorización, protección de borde con Azure API Management (APIM) y pipeline CI/CD automatizado en GitHub Actions hacia Azure Kubernetes Service (AKS).

---

## Arquitectura

```text
Cliente (curl / Postman)
        │
        ▼
Azure API Management (apim-devops-wendy-01)
  ├── Validación X-Parse-REST-API-Key (Named Value)
  ├── Validación firma/expiración X-JWT-KWY
  └── Control anti-replay (JWT único por transacción vía cache)
        │
        ▼
Azure Load Balancer (AKS Service: devops-microservice-svc)
        │
        ▼
AKS Cluster (aks-devops-pichincha / namespace: devops-pichincha)
  ├── Pod 1: devops-microservice (Java 21 + Spring Boot 3.4.1)
  ├── Pod 2: devops-microservice (Java 21 + Spring Boot 3.4.1)
  ├── HPA: devops-microservice-hpa (min: 2, max: 6, target CPU: 70%)
  └── jwt-replay-cache (Redis)
```

---

## Estructura del repositorio

```text
devops-assessment-pichincha/
├── .github/workflows/
│   └── deploy.yml       # Pipeline CI/CD (build, test, JaCoCo, análisis estático, Docker, rollback y deploy a AKS)
├── app/                 # Microservicio (Java 21 + Spring Boot + Gradle, TDD, Dockerfile)
├── infra/               # Manifiestos IaC (Kubernetes, HPA, Redis y política XML de APIM)
├── docs/                # Diagrama de arquitectura, estrategia de JWT y evidencias
├── azure-pipelines.yml  # Pipeline espejo en Azure DevOps (solo lectura / gate de gobernanza)
├── .gitignore
├── .editorconfig
└── README.md
```

---

## Contrato del microservicio

* **Endpoint público:** `https://apim-devops-wendy-01.azure-api.net/DevOps`
* **Método permitido:** `POST`

### Request (`POST /DevOps`)

Headers requeridos:
* `Content-Type: application/json`
* `X-Parse-REST-API-Key: <API_KEY>` (gestionada como Named Value en APIM; no se almacena en el repositorio)
* `X-JWT-KWY: <JWT_UNICO_POR_TRANSACCION>`

Body:
```json
{
  "message": "This is a test",
  "to": "Juan Perez",
  "from": "Rita Asturia",
  "timeToLifeSec": 45
}
```

### Response (`200 OK`)

```json
{
  "message": "Hello Juan Perez your message will be send"
}
```

### Comportamiento ante códigos y métodos HTTP

| Escenario | Código HTTP | Cuerpo | Capa que responde |
| :--- | :---: | :--- | :--- |
| `POST /DevOps` con API Key y JWT válido (primera vez) | `200 OK` | `{"message":"Hello Juan Perez your message will be send"}` | Microservicio (AKS) |
| API Key faltante/inválida o JWT inválido/expirado | `401 Unauthorized` | Mensaje de error de autorización | APIM |
| Reuso de un mismo JWT (`jti` / token ya utilizado) | `409 Conflict` | `ERROR` | APIM (anti-replay) |
| Otros métodos HTTP (`GET`, `PUT`, `DELETE`, `PATCH`) en local/AKS | `405 Method Not Allowed` | `ERROR` | Microservicio (Spring Boot) |
| Otros métodos HTTP (`GET`, `PUT`, `DELETE`, `PATCH`) vía APIM | `404 Not Found` | `Resource not found` | APIM (*request matching*) |

> **Nota sobre `405` vs `404` en APIM:** Azure API Management realiza el emparejamiento de ruta + método (`request matching`) antes de ejecutar la política `<inbound>`. Para mantener un catálogo OpenAPI limpio sin registrar métodos ficticios no soportados, en APIM solo se expone `POST /DevOps`, por lo que los verbos no registrados responden `404`. El microservicio en local/AKS sí rechaza cualquier método distinto de `POST` con `405` y la cadena `ERROR`.

---

## Generación de JWT único por transacción

Cada petición `POST /DevOps` requiere un token `X-JWT-KWY` firmado con algoritmo `HS256` que incluya un identificador único (`jti`) y expiración (`exp`), validado tanto en firma como en unicidad mediante caché en APIM (`used-jwt-{jti}`).

Ejemplo rápido con Python (reemplazando `<JWT_SECRET>` por la clave configurada en APIM):

```python
import time, uuid, jwt

payload = {
    "sub": "devops-assessment",
    "jti": str(uuid.uuid4()),
    "iat": int(time.time()),
    "exp": int(time.time()) + 300,
}

token = jwt.encode(payload, "<JWT_SECRET>", algorithm="HS256")
print(token)
```

---

## Cómo probar

### Vía Azure API Management (`HOST = apim-devops-wendy-01.azure-api.net`)

```bash
curl --location 'https://{{HOST}}/DevOps' \
--header 'Content-Type: application/json' \
--header 'X-Parse-REST-API-Key: {{API_KEY}}' \
--header 'X-JWT-KWY: {{JWT_TOKEN}}' \
--data '{
    "message": "This is a test",
    "to": "Juan Perez",
    "from": "Rita Asturia",
    "timeToLifeSec": 45
  }'
```

* **1.ª ejecución con JWT nuevo:** devuelve `200 OK` con `{"message":"Hello Juan Perez your message will be send"}`.
* **2.ª ejecución con el mismo JWT:** devuelve `409 Conflict` con `ERROR`.
* **Ejecución con API Key o JWT inválido:** devuelve `401 Unauthorized`.

### Pruebas y cobertura local

```bash
cd app
./gradlew clean check jacocoTestCoverageVerification
```

El reporte HTML de cobertura se genera en `app/build/reports/jacoco/test/html/`.

---

## Pipeline CI/CD (`.github/workflows/deploy.yml`)

El flujo se ejecuta de forma lineal en **GitHub Actions** como único escritor (*Single-Writer*) sobre AKS:

1. **Build, Test & Coverage:** compila con JDK 21 y Gradle, ejecuta pruebas automatizadas (TDD) y verifica la cobertura con JaCoCo publicando el reporte como artefacto.
2. **Static Code Review:** valida la ausencia de secretos/API Keys hardcodeadas y la integridad del workflow (`deploy.yml`).
3. **Build & Push Container Image:** verifica con `docker manifest inspect` si el tag solicitado ya existe en GHCR (`ghcr.io/<owner>/devops-microservice:<tag>`) para respetar la inmutabilidad de versiones. Si no existe, construye la imagen Docker y la publica usando el SHA del commit en `master` o el parámetro `version` en ejecución manual (`workflow_dispatch`).
4. **Deploy to Target Environment:** se autentica contra AKS utilizando el secret `KUBE_CONFIG`, actualiza la imagen del deployment `devops-microservice` en `devops-pichincha` y espera confirmación con `kubectl rollout status` (con rollback automático si falla).
5. **Notify Deploy (Simulated):** registra en el *Job Summary* el estado, entorno, versión y URL de la ejecución del despliegue.
6. **Manual Rollback in AKS:** disponible bajo demanda (`workflow_dispatch` con `action=rollback` y confirmación `confirm_rollback=ROLLBACK`) para revertir a la revisión anterior o a una revisión específica (`rollback_revision`).
7. **Notify Rollback (Simulated):** registra en el *Job Summary* el detalle de la reversión ejecutada.

- **Ramas:** `push` en `master`, `develop`, `feature/**`, `release/**`, `hotfix/**`, `fix/**` y `pull_request` hacia `master` y `develop`.
- **Despliegue bajo demanda:** disponible mediante `workflow_dispatch` indicando `action` (`deploy` / `rollback`), `version`, `rollback_revision`, `target_env` (`production` / `staging`) y `confirm_rollback`.
- **Gobernanza multi-plataforma (`azure-pipelines.yml`):** pipeline espejo de solo lectura en **Azure DevOps** para visibilidad y control de cambios (*Approval Gate*) sin mutar los pods de AKS (`ENABLE_AKS_WRITE=false`).

---

## Infraestructura, alta disponibilidad y escalado

* **Clúster AKS:** `aks-devops-pichincha` en el grupo de recursos `rg-devops-pichincha`.
* **Namespace:** `devops-pichincha`.
* **Balanceo y réplicas:** `devops-microservice-svc` (`LoadBalancer`) con mínimo **2 réplicas** en ejecución.
* **Crecimiento dinámico (HPA):** `devops-microservice-hpa` configurado con `MINPODS: 2`, `MAXPODS: 6` y umbral de CPU del `70%`.
* **Gestión de secretos:** API Key y secreto JWT almacenados como Named Values en APIM; acceso al clúster en CI/CD gestionado mediante el secret `KUBE_CONFIG` en GitHub Actions.
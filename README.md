# DevOps Technical Assessment - Banco Pichincha

Repositorio público con la implementación del microservicio REST `/DevOps`, infraestructura como código (IaC), contenedorización, protección de borde con Azure API Management (APIM) y pipeline CI/CD automatizado en GitHub Actions (con espejo de gobernanza en Azure DevOps) hacia Azure Kubernetes Service (AKS), integrando controles de seguridad y calidad con **Gitleaks**, **SonarQube Cloud** y **Snyk**.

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
│   └── deploy.yml              # Pipeline CI/CD (build, test, JaCoCo, Gitleaks, SonarQube, Snyk, Docker, rollback y deploy a AKS)
├── app/                        # Microservicio (Java 21 + Spring Boot + Gradle, TDD, Dockerfile)
├── infra/                      # Manifiestos IaC (Kubernetes, HPA, Redis, secret.yaml.example y política XML de APIM)
├── docs/                       # Diagrama de arquitectura, estrategia de JWT y evidencias
├── azure-pipelines.yml         # Pipeline espejo en Azure DevOps (CI + gate de gobernanza solo lectura)
├── sonar-project.properties    # Configuración de SonarQube Cloud (projectKey, organización, binarios y JaCoCo XML)
├── .gitignore
├── .editorconfig
└── README.md
```

---

## Contrato del microservicio

- **Endpoint público:** `https://apim-devops-wendy-01.azure-api.net/DevOps`
- **Método permitido:** `POST`

### Request (`POST /DevOps`)

Headers requeridos:
- `Content-Type: application/json`
- `X-Parse-REST-API-Key: <API_KEY>` (gestionada como Named Value en APIM; no se almacena en el repositorio)
- `X-JWT-KWY: <JWT_UNICO_POR_TRANSACCION>`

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

- **1.ª ejecución con JWT nuevo:** devuelve `200 OK` con `{"message":"Hello Juan Perez your message will be send"}`.
- **2.ª ejecución con el mismo JWT:** devuelve `409 Conflict` con `ERROR`.
- **Ejecución con API Key o JWT inválido:** devuelve `401 Unauthorized`.

### Pruebas, cobertura y escaneo de seguridad en local

```bash
cd app
./gradlew clean check jacocoTestReport jacocoTestCoverageVerification
```

- El reporte HTML de cobertura se genera en `app/build/reports/jacoco/test/html/`.
- El reporte XML consumido por SonarQube Cloud se genera en `app/build/reports/jacoco/test/jacocoTestReport.xml`.

Para validar dependencias con **Snyk CLI** en local (desde la raíz del repositorio y con JDK 21):

```bash
snyk test --file=app/build.gradle --severity-threshold=high
```

---

## Calidad, seguridad y gates de CI/CD

El repositorio integra tres controles automatizados sobre **GitHub Actions** y **Azure DevOps**:

- **Gitleaks:** escaneo de secretos en el repositorio antes del análisis estático (`gitleaks/gitleaks-action@v2` en GitHub Actions y verificación estática en Azure DevOps). Las plantillas de configuración como `infra/k8s/secret.yaml.example` utilizan marcadores `CHANGE_ME`.
- **SonarQube Cloud (`sonar-project.properties`):**
  - Proyecto: `waleskacv_devops-assessment-pichincha` (organización `waleskacv`, modo *CI-based analysis* con *Automatic Analysis* deshabilitado).
  - *Quality Gate* asignado: **Sonar way (Built-in)** por defecto del plan gratuito.
  - Para cumplir la restricción del plan gratuito sobre ramas no principales, `sonar.qualitygate.wait=true` se ejecuta únicamente en **`master`** (en otras ramas el análisis se ejecuta con `wait=false`).
  - Los insumos compilados (`app/build/classes/java/main`, `app/build/classes/java/test` y `app/build/reports/jacoco/test/jacocoTestReport.xml`) se empaquetan en `sonar-inputs.tar.gz` desde el job de build y se restauran antes del escaneo, junto con `fetch-depth: 0` para preservar la información SCM.
- **Snyk (Open Source & dependencias Gradle):**
  - Ejecución sobre `app/build.gradle` con umbral `--severity-threshold=high` y **JDK 21** fijado explícitamente (`JAVA_HOME` y `org.gradle.java.home`).
  - Reutilización de caché de Gradle y reintentos con espera incremental en GitHub Actions para mitigar límites de tasa transitorios (`429 Too Many Requests`).
  - Publicación de `snyk-report.json` como artefacto de auditoría en ambos pipelines.

### Política de ramas `hotfix/*`

| Tipo de rama | Comportamiento de SonarQube y Snyk |
| :--- | :--- |
| Ramas estándar (`master`, `develop`, `feature/*`, `release/*`, `fix/*`) | **Bloqueante:** detiene el pipeline si el *Quality Gate* (en `master`) o Snyk detectan fallos/vulnerabilidades `high`. |
| Ramas de emergencia (`hotfix/*`) | **No bloqueante:** emite alertas en el log y en el *Job Summary*, permitiendo avanzar despliegues urgentes. |

---

## Pipeline CI/CD (`.github/workflows/deploy.yml`)

El flujo se ejecuta en **GitHub Actions** como único escritor (*Single-Writer*) sobre AKS:

1. **Build, Test & Coverage:** compila con JDK 21 y Gradle, ejecuta pruebas automatizadas (TDD), genera y verifica cobertura con JaCoCo, publica el reporte HTML y empaqueta `sonar-inputs.tar.gz` (XML de JaCoCo + clases compiladas).
2. **Static Code Review (Sonar & Snyk):** ejecuta Gitleaks, restaura el paquete de insumos de JaCoCo/clases, corre **SonarQube Cloud** y ejecuta **Snyk CLI** con JDK 21 y publicación de `snyk-report.json`.
3. **Build & Push Container Image:** verifica con `docker manifest inspect` si el tag solicitado ya existe en GHCR (`ghcr.io/<owner>/devops-microservice:<tag>`) para respetar la inmutabilidad de versiones. Si no existe, construye la imagen Docker y la publica usando el SHA del commit en `master` o el parámetro `version` en ejecución manual (`workflow_dispatch`).
4. **Deploy to Target Environment:** se autentica contra AKS utilizando el secret `KUBE_CONFIG`, actualiza la imagen del deployment `devops-microservice` en `devops-pichincha` y espera confirmación con `kubectl rollout status` (con rollback automático si falla).
5. **Notify Deploy (Simulated):** registra en el *Job Summary* el estado, entorno, versión y URL de la ejecución del despliegue.
6. **Manual Rollback in AKS:** disponible bajo demanda (`workflow_dispatch` con `action=rollback` y confirmación `confirm_rollback=ROLLBACK`) para revertir a la revisión anterior o a una revisión específica (`rollback_revision`).
7. **Notify Rollback (Simulated):** registra en el *Job Summary* el detalle de la reversión ejecutada.

- **Ramas:** `push` en `master`, `develop`, `feature/**`, `release/**`, `hotfix/**`, `fix/**` y `pull_request` hacia `master` y `develop`.
- **Despliegue bajo demanda:** disponible mediante `workflow_dispatch` indicando `action` (`deploy` / `rollback`), `version`, `rollback_revision`, `target_env` (`production` / `staging`) y `confirm_rollback`.

---

## Gobernanza multi-plataforma (`azure-pipelines.yml`)

Pipeline espejo en **Azure DevOps** que valida el CI y actúa como *Approval Gate* de solo lectura para producción sin mutar los pods de AKS (`ENABLE_AKS_WRITE=false`):

- **1.1 Build, Tests & JaCoCo Coverage:** ejecuta pruebas y publica el reporte `JaCoCoReport` mediante `PublishBuildArtifacts@1`.
- **1.2 SonarQube Quality Gate:** valida ausencia de claves privadas en el repo, instala `sonar-scanner` CLI si no está presente en el agente y ejecuta el análisis contra SonarQube Cloud.
- **1.3 Snyk Vulnerability Gate:** fija JDK 21 (`JavaToolInstaller@0` + `JAVA_HOME`), ejecuta `snyk test --file=app/build.gradle --severity-threshold=high` y publica `SnykReport` (`snyk-report.json`).
- **2. Production Gate (Read-Only):** etapa de gobernanza sobre el entorno `pichincha-prod-readonly` que verifica el esquema *Single-Writer*.

### Secretos y variables requeridos

| Plataforma | Ubicación | Nombres |
| :--- | :--- | :--- |
| **GitHub Actions** | Repository Secrets | `SONAR_TOKEN`, `SNYK_TOKEN`, `KUBE_CONFIG` |
| **GitHub Actions** | Repository Variables | `ENABLE_CD_DEPLOY` |
| **Azure DevOps** | Library → Variable group **`sonar-snyk-secrets`** | `SONAR_TOKEN`, `SNYK_TOKEN` (marcadas como secretas) |

---

## Infraestructura, alta disponibilidad y escalado

- **Clúster AKS:** `aks-devops-pichincha` en el grupo de recursos `rg-devops-pichincha`.
- **Namespace:** `devops-pichincha`.
- **Balanceo y réplicas:** `devops-microservice-svc` (`LoadBalancer`) con mínimo **2 réplicas** en ejecución.
- **Crecimiento dinámico (HPA):** `devops-microservice-hpa` configurado con `MINPODS: 2`, `MAXPODS: 6` y umbral de CPU del `70%`.
- **Gestión de secretos:** API Key y secreto JWT almacenados como Named Values en APIM; acceso al clúster en CI/CD gestionado mediante el secret `KUBE_CONFIG` en GitHub Actions; tokens de calidad y seguridad almacenados como secretos en GitHub Actions y en el Variable Group `sonar-snyk-secrets` de Azure DevOps.
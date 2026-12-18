# Seguridad en el borde: API Key y JWT único (`X-JWT-KWY`)

## Responsabilidades
- **`X-Parse-REST-API-Key`:** se valida en el API Manager / Gateway (inyectado desde variables/bóveda, nunca hardcodeado en el microservicio).
- **`X-JWT-KWY`:** se valida firma y vigencia (`exp`) en el borde, y se verifica unicidad por transacción almacenando el `jti` (o token) en caché/Redis con TTL. Si un JWT se reutiliza, el borde responde `409 Conflict` (`ERROR`).

## Generar un JWT único de prueba (Python)
```bash
python3 -c "
import jwt, time, uuid, os
secret = os.environ['JWT_HS256_SECRET']
now = int(time.time())
payload = {'sub': 'devops-eval', 'iat': now, 'exp': now + 300, 'jti': str(uuid.uuid4())}
print(jwt.encode(payload, secret, algorithm='HS256'))
"
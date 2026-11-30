# ms-monitoreo

Microservicio de monitoreo de focos de incendio forestal (EP3). Consume de AWS SQS los reportes creados por
`ms-reportes`, crea un `Foco` en estado POSIBLE y permite al operador confirmarlo o descartarlo, asignarle brigadas
y a los brigadistas informar su avance. Puerto 8082, base `monitoreo_db` (PostgreSQL).

## Estados del foco

POSIBLE -> ACTIVO -> CONTROLADO -> EXTINGUIDO, y POSIBLE -> DESCARTADO. Cualquier otro cambio responde 409.
Al EXTINGUIR se cierran las asignaciones abiertas.

## Endpoints

| Metodo y ruta | Rol |
|---|---|
| `GET /api/focos`, `GET /api/focos/{id}` | OPERADOR, ADMIN, BRIGADISTA |
| `PUT /api/focos/{id}/confirmar` | OPERADOR (antes llama a `PUT {REPORTES_URL}/api/reportes/{reporteId}/estado` con CONFIRMADO) |
| `PUT /api/focos/{id}/descartar` `{"motivo":"FALSA_ALARMA o DUPLICADO"}` | OPERADOR (llama antes a ms-reportes con DESCARTADO) |
| `POST /api/focos/{id}/asignaciones` `{"brigadaId":1}` | OPERADOR (foco ACTIVO, brigada activa y libre) |
| `PUT /api/focos/{id}/avance` `{"estado":"CONTROLADO o EXTINGUIDO"}` | BRIGADISTA con asignacion abierta en ese foco |
| `GET /actuator/health` | publico |

Errores: JSON `{"status":409,"error":"Conflict","mensaje":"..."}` (400, 401, 403, 404, 409, 503). Los servicios remotos
caidos o con timeout (conexion 2 s, lectura 3 s) responden 503; 404 remoto -> 404, 409 remoto -> 409, 401/403 remoto -> 403.
Cada respuesta incluye la cabecera `X-Instance` (hostname del contenedor).

## Consumidor SQS

- Long polling de 10 s (`@Scheduled(fixedDelay)`), hasta 10 mensajes por lote.
- Cada mensaje se procesa en `ReporteCreadoProcesador` (bean transaccional aparte). El mensaje se borra de la cola solo despues del commit,
  desde `ReporteCreadoConsumidor` (no transaccional).
- Idempotente: si el `reporteId` ya existe (tambien ante insercion concurrente) se da por procesado y se borra.
- Mensaje invalido o con error: no se borra; SQS lo reentrega y lo envia a la DLQ tras 3 intentos (redrive de la cola, fuera de este servicio).
- Cuerpo esperado: `{"tipo":"ReporteCreado","reporteId":1,"usuarioId":2,"descripcion":"...","latitud":-33.4,"longitud":-70.6,"creadoEn":"2026-11-30T22:00:00Z"}`.
  Se exigen `tipo`, `reporteId`, `latitud` y `longitud`.

## Variables de entorno

| Variable | Defecto | Descripcion |
|---|---|---|
| `SERVER_PORT` | 8082 | Puerto |
| `DB_URL` | `jdbc:postgresql://localhost:5432/monitoreo_db` | JDBC |
| `DB_USER` / `DB_PASSWORD` | `postgres` / vacio | Credenciales de BD |
| `JWT_SECRET` | **obligatoria** | HS256, minimo 32 bytes, igual que ms-usuarios |
| `REPORTES_URL` | `http://localhost:8081` | ms-reportes |
| `USUARIOS_URL` | `http://localhost:8083` | ms-usuarios |
| `SQS_ENABLED` | `true` | Activa el consumidor |
| `SQS_QUEUE_URL` | (vacio) | Obligatoria si `SQS_ENABLED=true` |
| `AWS_REGION` | `us-east-1` | Region |
| `SQS_ENDPOINT` | (vacio) | Solo emulador local (ElasticMQ) |
| `EUREKA_URL` | `http://localhost:8761/eureka/` | Registro |
| `EUREKA_ENABLED` | `true` | Activa Eureka |
| `PUBLIC_HOST` | `localhost` | Hostname con el que se registra en Eureka |

Las credenciales AWS salen de `DefaultCredentialsProvider` (rol de instancia, variables de entorno, etc.). No hay claves en el codigo.

## Ejecutar

```bash
export JWT_SECRET='cambia-esto-por-un-secreto-de-32-bytes-o-mas'
export DB_PASSWORD='...'
export SQS_ENABLED=false EUREKA_ENABLED=false   # modo local sin AWS ni Eureka
mvn spring-boot:run
```

## Probar

```bash
mvn verify
```

Los tests usan H2 (modo PostgreSQL), SQS y servicios remotos simulados (Mockito y `MockRestServiceServer`); no usan red ni Docker.

## Docker

```bash
docker build -t incendios/ms-monitoreo:local .
docker run --rm -p 8082:8082 -e JWT_SECRET=... -e DB_URL=... -e DB_USER=... -e DB_PASSWORD=... \
  -e SQS_QUEUE_URL=... -e EUREKA_ENABLED=false incendios/ms-monitoreo:local
```

Imagen multi-stage (Maven + JRE 21 alpine), usuario no root, `HEALTHCHECK` sobre `/actuator/health`. Los tests no corren dentro del build de la imagen.

## Pipeline
`.github/workflows/ci-cd.yml` (GitHub Actions):

1. **Build y test:** ejecuta `mvn verify` en cada push a `main` o `develop` y en cada pull request.
2. **Imagen:** solo en `main`, construye la imagen y la publica en Amazon ECR con el SHA del commit y `latest`.
3. **Despliegue:** solo en `main`, `scripts/deploy.sh` actualiza el servicio `incendios_ms-monitoreo` de Docker Swarm mediante SSM.

Requiere los secretos `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` y `AWS_SESSION_TOKEN`, que se renuevan con cada sesión del Learner Lab. La infraestructura se crea antes, desde el repositorio `incendios-infra`.


## Limitaciones

- En `confirmar`/`descartar` se llama primero a ms-reportes y luego se guarda: si el guardado local falla despues de que ms-reportes cambio, quedan desalineados (no hay saga ni compensacion).
- La asignacion exclusiva de brigada la garantiza el indice unico parcial `uq_brigada_ocupada`, que solo se crea en PostgreSQL; en H2 solo se valida por consulta.
- La DLQ y su `maxReceiveCount=3` se configuran en la cola SQS, no en este servicio.
- No se ha probado contra AWS SQS real ni contra PostgreSQL real; solo con los tests automaticos descritos.

## Uso de IA

Código y documentación desarrollados con apoyo de Claude (Anthropic).

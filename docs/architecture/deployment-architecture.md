# Deployment architecture

## Implemented: local Docker Compose

```mermaid
flowchart LR
    b([Browser]) -->|localhost:3000| fe[frontend<br/>nginx]
    fe -->|backend:8080| be[backend<br/>Java 21 JRE, non-root]
    dev([API client]) -->|localhost:8080| be
    be --> db[(db<br/>postgres:17-alpine)]
    db --- vol[[db-data volume]]
```

Health checks order the start-up: database, then API, then UI. Services restart unless stopped, and
nginx and the API run as non-root users. Configuration and the password come
from environment variables (`.env`, not committed).

## Proposed for production (not built or tested)

```mermaid
flowchart LR
    u([Users]) --> cdn[CloudFront]
    cdn --> s3[S3: static UI]
    cdn -->|/api| alb[Load balancer, TLS]
    alb --> a1[ECS Fargate task, AZ 1]
    alb --> a2[ECS Fargate task, AZ 2]
    a1 --> rds[(RDS PostgreSQL Multi-AZ)]
    a2 --> rds
    sm[Secrets Manager] -.-> a1
    sm -.-> a2
```

| Concern | Approach |
|---------|----------|
| Authentication | Required before any exposure: an identity provider in front of or inside the API |
| Secrets | Secrets Manager, injected as environment variables; rotate |
| Health | Load balancer on `/actuator/health/readiness`, task restarts on liveness |
| Logs | Standard output to CloudWatch; add a request correlation id |
| Monitoring | Add Micrometer metrics (latency, error rate, pool saturation); alarms on 5xx and database connections. Only health is exposed today |
| Pipeline | CI builds and tests; a deploy job would push images and roll the service |
| Migrations | Today Flyway runs at start-up (it takes a database lock, so instances do not collide). In production run it as a one-off step before the rollout, with a higher `DB_STATEMENT_TIMEOUT`: the 5-second limit applies to migrations too, and a slower one stops start-up |
| Rollback | Redeploy the previous image. Keep migrations backward compatible (add first, remove a release later); restore from point-in-time backup only for data damage |
| Database access | Private subnets; the application user without DDL rights once migrations run separately |

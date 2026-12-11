# Contact Management System

Full stack contact manager:

- Backend: Java 21, Spring Boot 3, Spring Data JPA, Hibernate, PostgreSQL
- Frontend: React 18, Vite, Bootstrap 5, Axios
- Logging: SLF4J + Logback
- Testing: JUnit 5, Mockito (Spring Boot Test)

## Project layout

```
backend/    Spring Boot application
frontend/   React application
```

Backend packages follow a layered architecture:

| Package         | Responsibility                          |
|-----------------|-----------------------------------------|
| config          | Spring configuration classes            |
| controller      | REST endpoints                          |
| dto             | Request / response models               |
| entity          | JPA entities (database tables)          |
| enums           | Shared enumerations                     |
| exception       | Custom exceptions, global error handler |
| repository      | Spring Data JPA repositories            |
| security        | Authentication and authorization        |
| service         | Business logic                          |

## Requirements

- JDK 21 or later (JDK 23 is fine)
- Node.js 20 or later
- PostgreSQL 14 or later (local instance or Docker)

## Database configuration

The backend reads the connection settings from environment variables, so no
credentials are stored in the repository:

| Variable      | Default |
|---------------|---------|
| `DB_URL`      | `jdbc:postgresql://localhost:5432/contact_management` |
| `DB_USERNAME` | `postgres` |
| `DB_PASSWORD` | *(empty)* |
| `JWT_SECRET`  | *(required - no default; startup fails if blank)* |

Create the `contact_management` database before starting the backend. Either
use pgAdmin (right-click **Databases** > **Create** > **Database...**) or run:

```sql
CREATE DATABASE contact_management;
```

See `docs/POSTGRESQL_SETUP.md` for full pgAdmin / SQL Shell steps.

## Run the backend

`JWT_SECRET` has no default and the application refuses to start without it.
Generate a random secret once and reuse it across restarts - for example, add
`JWT_SECRET=<generated value>` to the root `.env` (git-ignored, loaded by
`application.yml`). To set it for the current shell session only:

```powershell
$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:JWT_SECRET = (-join ($bytes | ForEach-Object { $_.ToString('x2') }))
cd backend
.\mvnw.cmd spring-boot:run
```

If `.env` already defines `JWT_SECRET`, skip the export: an environment variable
overrides the value loaded from the file. Never commit a real secret.

Public health endpoint:

```
GET http://localhost:8080/api/health
```

```json
{
  "status": "UP",
  "application": "ContactManagementSystem",
  "timestamp": "2026-12-04T15:30:00Z"
}
```

Actuator health check: http://localhost:8080/actuator/health

Spring Security is enabled with a stateless JWT filter chain
(`security/AuthSecurityConfig.java`):

- **Public:** `POST /api/auth/register`, `POST /api/auth/login`,
  `GET /api/health`, and the actuator health/info endpoints.
- **Authenticated:** every other `/api/**` endpoint requires a valid Bearer
  token, and contacts are scoped to the owning user.

The JWT signing secret comes from the `JWT_SECRET` environment variable and has
no default, so the backend will not start without it. Copy `.env.example` to
`.env` and set a value (the file is git-ignored). See `docs/JWT_AUTH.md` for the
full authentication flow.

## Run the frontend

```powershell
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. The dev server proxies `/api` calls to the backend
on port 8080.

## Build and test

```powershell
cd backend
.\mvnw.cmd clean test

cd ..\frontend
npm run build
```

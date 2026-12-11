# PostgreSQL Database Setup

This backend talks to PostgreSQL through Spring Data JPA / Hibernate.
Connection settings are never stored in Git; they are supplied through
environment variables (see `.env.example`).

| Variable      | Purpose                    | Default |
|---------------|----------------------------|---------|
| `DB_URL`      | JDBC connection string     | `jdbc:postgresql://localhost:5432/contact_management` |
| `DB_USERNAME` | PostgreSQL login           | `postgres` |
| `DB_PASSWORD` | PostgreSQL login password  | *(empty)* |
| `JWT_SECRET`  | JWT signing secret (**required, no default**) | *(none - startup fails if blank)* |
| `JWT_EXPIRATION_MS` | JWT lifetime in milliseconds | `3600000` |

## 1. Create the database in pgAdmin

1. Open **pgAdmin** and connect to your local server (usually
   `localhost:5432`, user `postgres`).
2. In the browser tree, right-click **Databases** and choose
   **Create > Database...**.
3. Enter `contact_management` as the **Database** name and click **Save**.
4. Confirm `contact_management` appears under **Databases**.

Equivalent SQL, if you prefer the **Query Tool**:

```sql
CREATE DATABASE contact_management
    WITH ENCODING 'UTF8';
```

## 2. (Optional) Create a dedicated application user

Using the `postgres` superuser is fine for local development. For a separate
login, open the **Query Tool** and run:

```sql
CREATE ROLE cms_user WITH LOGIN PASSWORD 'change-me';
GRANT ALL PRIVILEGES ON DATABASE contact_management TO cms_user;
```

On PostgreSQL 15 and later, `GRANT ALL PRIVILEGES ON DATABASE` does not let the
role create tables in the `public` schema. Run the following while connected to
`contact_management`:

```sql
GRANT ALL ON SCHEMA public TO cms_user;
```

Then use `cms_user` for `DB_USERNAME` and `change-me` for `DB_PASSWORD`.

## 3. Provide the credentials as environment variables

PowerShell (current session):

```powershell
$env:DB_URL      = "jdbc:postgresql://localhost:5432/contact_management"
$env:DB_USERNAME = "cms_user"
$env:DB_PASSWORD = "change-me"
# Required: the backend refuses to start without a JWT secret.
$env:JWT_SECRET  = "<a long random secret>"
```

Or use the `postgres` superuser instead by setting `DB_USERNAME=postgres` and
the matching password.

Do not commit these values. `.env` is ignored by `.gitignore`; only
`.env.example` with placeholders is tracked.

## 4. Verify the connection with the Spring Boot application

`JWT_SECRET` has no default, so set it before starting the backend (Spring
creates `JwtService` during startup and fails if the secret is blank):

```powershell
$env:JWT_SECRET = "<a long random secret>"
cd backend
.\mvnw.cmd spring-boot:run
```

Successful startup means Hibernate connected and schema management ran (the log
no longer shows a datasource/Hikari connection error). You can also check:

```powershell
Invoke-RestMethod http://localhost:8080/api/health
```

Use the `dev` profile only when you need to debug the generated SQL:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

The `dev` profile (see `application-dev.yml`) enables `show-sql` and
`org.hibernate.SQL` / bind-parameter logging. SQL logging stays off by default.

## Schema management

`spring.jpa.hibernate.ddl-auto` is set to `update` for the development
environment: Hibernate adds missing tables/columns without dropping existing
data. Do not use `create` or `create-drop` against a shared database.

## Notes

- Default port is `5432`. If your instance uses another port, change it in
  `DB_URL`.
- `pgAdmin` manages PostgreSQL only; it is the correct tool for this project.

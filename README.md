# paystub-analyzer

Upload a New York State Office of the State Comptroller (NYS OSC) paystub PDF and get it itemized: gross pay, each tax, before-tax and after-tax deductions, net pay, and year-to-date totals.

This is a personal learning project. The app is split into an API, a background worker and a web front end so it can be containerized and deployed to AWS EKS while practicing modern DevOps.

## Architecture

```
Browser ──▶ web (Spring MVC + Thymeleaf + JS, login required)
              │  proxies /api/**
              ▼
            api (Spring REST) ──▶ S3: original PDFs (encrypted)
              │                ──▶ PostgreSQL: upload status, parsed results
              ▼
            SQS: parse jobs (message body = upload id, DLQ after 3 attempts)
              │
              ▼
           worker ──▶ read PDF from S3 → parse → save to DB → delete original PDF
```

| Module | What it does | Port |
|---|---|---|
| `services/parser` | Plain Java + PDFBox parser. No Spring, no network access | - |
| `services/common` | JPA entities, Flyway migrations, S3/SQS clients | - |
| `services/api` | REST API for upload, list, detail and delete. Runs Flyway migrations | 8081 |
| `services/worker` | SQS long polling on a virtual thread, parses and stores results | 8082 (health only) |
| `services/web` | Login, upload page and results page. Proxies `/api/**` to the API | 8080 |

Repository layout:

```
services/            application code (Maven modules)
local/localstack/    LocalStack init script for local S3 and SQS
Dockerfile           one image definition for api, worker and web
docker-compose.yml   the whole stack for local runs
pom.xml              Maven parent / aggregator
```

Infrastructure code (Terraform, Helm, GitHub Actions) will live next to `services/` at the top level.

Stack: Java 25, Spring Boot 4.2, Maven, PostgreSQL 17, AWS SDK for Java v2, Apache PDFBox 3.

## Running locally

Everything runs in Docker on your machine. No AWS account is needed: [LocalStack](https://github.com/localstack/localstack) emulates S3 and SQS in a container.

Requirements: Docker with Compose v2.

```bash
cp .env.example .env        # set APP_PASSWORD in .env (git-ignored)
docker compose up --build
```

Open http://localhost:8080 and sign in as `david` with your `APP_PASSWORD`.

What starts, in order:

1. `postgres` and `localstack`. `local/localstack/init-aws.sh` creates the S3 bucket and the SQS queue with its DLQ.
2. `api` once both are healthy. It runs the Flyway migrations.
3. `worker` and `web` once the API reports ready.

All three apps are built from the same multi-stage `Dockerfile` with `--build-arg MODULE=api|worker|web`. Useful commands:

```bash
docker compose logs -f worker          # watch parse jobs
docker compose up --build api          # rebuild one app after a code change
docker compose down -v                 # stop and delete all local data
```

### Running the apps from an IDE instead

Start only the dependencies with `docker compose up -d postgres localstack`, build with `./mvnw verify` (JDK 25), then run each app with:

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_ENDPOINT_URL=http://localhost:4566
java -jar services/api/target/api-0.1.0-SNAPSHOT.jar
java -jar services/worker/target/worker-0.1.0-SNAPSHOT.jar
APP_PASSWORD=choose-a-password java -jar services/web/target/web-0.1.0-SNAPSHOT.jar
```

### Running tests

```bash
./mvnw verify                                   # needs JDK 25
# or without a local JDK:
docker run --rm -v "$PWD":/src -v "$HOME/.m2":/root/.m2 -w /src \
  maven:3.9-eclipse-temurin-25 mvn -B verify
```

### Configuration

`docker-compose.yml` already sets these for the containers. The defaults below apply when you run an app outside Docker.

| Variable | Used by | Default |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | api, worker | local compose values |
| `AWS_REGION` | api, worker | `us-east-1` |
| `AWS_ENDPOINT_URL` | api, worker | empty (real AWS). Locally `http://localhost:4566` |
| `PAYSTUB_BUCKET` | api, worker | `paystub-uploads` |
| `PAYSTUB_QUEUE_URL` | api, worker | LocalStack queue URL |
| `PAYSTUB_KMS_KEY_ID` | api | empty uses SSE-S3; set it to use SSE-KMS |
| `DELETE_ORIGINAL_AFTER_PARSE` | worker | `true` |
| `API_BASE_URL` | web | `http://localhost:8081` |
| `APP_USERNAME`, `APP_PASSWORD` | web | `david`, none (required) |
| `COOKIE_SECURE` | web | `false`. Set `true` behind HTTPS |

AWS credentials come from the SDK default provider chain: environment variables locally, EKS Pod Identity (or IRSA) in the cluster. Never put access keys in config files.

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/paystubs` | `multipart/form-data` field `file` (PDF, max 5 MB). Returns `202` with `{id, status}` |
| `GET` | `/api/paystubs` | Summaries of the 100 most recent uploads |
| `GET` | `/api/paystubs/{id}` | Status and parsed result (items, totals, validation) |
| `DELETE` | `/api/paystubs/{id}` | Deletes the result and the original PDF |
| `GET` | `/actuator/health/liveness`, `/readiness` | Kubernetes probes (all three apps) |

## Parser

`NysOscPaystubParser` assumes a PeopleSoft-style pay advice. It looks for the section headers `HOURS AND EARNINGS`, `TAXES`, `BEFORE-TAX DEDUCTIONS`, `AFTER-TAX DEDUCTIONS` and `EMPLOYER PAID BENEFITS`, and splits side-by-side sections into columns by x position. Amounts are assigned to current or YTD by their position under the `Current` and `YTD` labels. It then reads the `TOTAL GROSS ... NET PAY` summary table and checks that gross − taxes − deductions = net pay.

NYS-specific details it accounts for:

- 414(h) retirement contributions (ERS/TRS Tier 6) are pre-tax for federal tax but taxable for New York State, so federal taxable gross is shown separately.
- NYSHIP health insurance, NYS Deferred Compensation (457), Flex Spending and union dues are classified as deductions.

Tests use a synthetic paystub generated in code (`FakePaystubPdf`). **The parser has not yet been checked against a real OSC paystub.** To tune it for your own stub, print the word positions locally and adjust the header lists or rules:

```bash
./mvnw -q -pl services/parser compile exec:java \
  -Dexec.mainClass=io.github.davidk9411.paystub.parser.LayoutDump \
  -Dexec.args="/path/to/my-stub.pdf"

# or without a local JDK (the PDF folder is mounted read-only and is never uploaded anywhere)
docker run --rm -v "$PWD":/src -v "$HOME/.m2":/root/.m2 -v /path/to/folder:/stubs:ro -w /src \
  maven:3.9-eclipse-temurin-25 mvn -q -pl services/parser compile exec:java \
  -Dexec.mainClass=io.github.davidk9411.paystub.parser.LayoutDump -Dexec.args=/stubs/my-stub.pdf
```

The output contains personal data. Do not paste it into issues, pull requests or any external service.

## Privacy

- Real paystubs are never committed. `.gitignore` blocks `*.pdf` and `samples/` (test resources excepted).
- The parser skips everything above the first section header (name, address, employee ID) and stores only item names and amounts.
- S3 objects are always encrypted at rest, and the original PDF is deleted once parsed.
- Logs contain upload IDs and statuses only, never amounts.
- The web app requires login and CSRF tokens. The API is meant to be reachable only inside the cluster (ClusterIP).

## DevOps exercises

The repository has the application code and a Docker Compose setup for local runs. These are the parts left to build by hand:

- [ ] Harden the `Dockerfile` (image scanning, distroless or `spring-boot:build-image`, layered jars)
- [ ] GitHub Actions: `./mvnw verify` → build images → push to ECR (authenticate to AWS with OIDC)
- [ ] Terraform: VPC, EKS, RDS (PostgreSQL), S3 (public access blocked, lifecycle rule), SQS with DLQ, ECR, KMS
- [ ] Least-privilege S3 and SQS access for api and worker through EKS Pod Identity
- [ ] Helm charts and GitOps deployment with Argo CD
- [ ] Autoscale the worker on SQS queue depth with KEDA
- [ ] Ingress (ALB) with HTTPS, `COOKIE_SECURE=true`, and a NetworkPolicy restricting access to the API
- [ ] Observability: Micrometer / OpenTelemetry → Prometheus and Grafana
- [ ] Migration ordering in Kubernetes: Compose waits for the API before starting the worker, but Kubernetes does not. Run Flyway from an init container or a separate Job

## Contributing workflow

`main` is protected. Work on a `feature/<name>` or `bugfix/<name>` branch and merge through a pull request.

```bash
git switch -c feature/my-change
# ... commit ...
git push -u origin feature/my-change   # then open a pull request on GitHub
```


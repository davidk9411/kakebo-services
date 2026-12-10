# paystub-analyzer

NYS OSC(뉴욕주 감사원실) 급여명세서 PDF를 올리면 총급여, 세금 종류별 금액, 세전/세후 공제, 실수령액, YTD를 항목별로 정리해 주는 개인 프로젝트입니다. API, 워커, 웹을 나눠 만들고 AWS EKS에 배포하면서 DevOps를 연습하는 것이 목표입니다.

## 구조

```
브라우저 ──▶ web (Spring MVC + Thymeleaf + JS, 로그인)
                │  /api/** 프록시
                ▼
              api (Spring REST) ──▶ S3: 원본 PDF (암호화)
                │                ──▶ PostgreSQL: 업로드 상태, 파싱 결과
                ▼
              SQS: 파싱 작업 (메시지 본문 = 업로드 id, DLQ 3회)
                │
                ▼
             worker ──▶ S3에서 PDF 읽기 → 파싱 → DB 저장 → 원본 PDF 삭제
```

| 모듈 | 내용 | 포트 |
|---|---|---|
| `parser` | 순수 Java + PDFBox 파서. Spring, 네트워크 의존성 없음 | - |
| `common` | JPA 엔티티, Flyway 마이그레이션, S3/SQS 클라이언트 | - |
| `api` | 업로드, 목록, 상세, 삭제 REST API. Flyway 마이그레이션 실행 | 8081 |
| `worker` | SQS long polling(가상 스레드), 파싱, 저장 | 8082 (헬스체크만) |
| `web` | 로그인, 업로드 화면, 결과 화면. `/api/**`를 api로 프록시 | 8080 |

기술: Java 25, Spring Boot 4.2, Maven, PostgreSQL 17, AWS SDK v2, Apache PDFBox 3.

## 로컬 실행

필요한 것: JDK 25, Docker.

```bash
# 1) PostgreSQL + LocalStack(S3, SQS) 실행. 버킷과 큐는 local/localstack/init-aws.sh가 만듭니다.
docker compose up -d

# 2) 빌드
./mvnw verify

# 3) 앱 세 개 실행 (터미널 세 개, 또는 IDE)
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_ENDPOINT_URL=http://localhost:4566
java -jar api/target/api-0.1.0-SNAPSHOT.jar
java -jar worker/target/worker-0.1.0-SNAPSHOT.jar
APP_PASSWORD=원하는비밀번호 java -jar web/target/web-0.1.0-SNAPSHOT.jar
```

http://localhost:8080 에서 `david` / `APP_PASSWORD`로 로그인합니다. api를 먼저 띄워야 DB 스키마가 만들어집니다(worker는 스키마 검증만 합니다).

### 환경 변수

| 변수 | 사용처 | 기본값 |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | api, worker | 로컬 compose 값 |
| `AWS_REGION` | api, worker | `us-east-1` |
| `AWS_ENDPOINT_URL` | api, worker | 비어 있음(AWS). 로컬은 `http://localhost:4566` |
| `PAYSTUB_BUCKET` | api, worker | `paystub-uploads` |
| `PAYSTUB_QUEUE_URL` | api, worker | LocalStack 큐 URL |
| `PAYSTUB_KMS_KEY_ID` | api | 비어 있으면 SSE-S3, 있으면 SSE-KMS |
| `DELETE_ORIGINAL_AFTER_PARSE` | worker | `true` |
| `API_BASE_URL` | web | `http://localhost:8081` |
| `APP_USERNAME`, `APP_PASSWORD` | web | `david`, 없음(필수) |
| `COOKIE_SECURE` | web | `false`. HTTPS 뒤에서는 `true` |

AWS 자격 증명은 SDK 기본 체인을 씁니다. 로컬은 환경 변수, EKS에서는 Pod Identity(또는 IRSA)를 쓰고, 액세스 키를 설정 파일에 넣지 않습니다.

## API

| 메서드 | 경로 | 설명 |
|---|---|---|
| `POST` | `/api/paystubs` | `multipart/form-data`의 `file`(PDF, 5MB 이하). `202`와 `{id, status}` 반환 |
| `GET` | `/api/paystubs` | 최근 100개 요약 |
| `GET` | `/api/paystubs/{id}` | 상태와 파싱 결과(항목, 합계, 검증) |
| `DELETE` | `/api/paystubs/{id}` | 결과와 원본 PDF 삭제 |
| `GET` | `/actuator/health/liveness`, `/readiness` | Kubernetes 프로브 (세 앱 모두) |

## 파서

`NysOscPaystubParser`는 PeopleSoft 형식의 명세서를 가정합니다. `HOURS AND EARNINGS`, `TAXES`, `BEFORE-TAX DEDUCTIONS`, `AFTER-TAX DEDUCTIONS`, `EMPLOYER PAID BENEFITS` 섹션 헤더를 찾고, 한 줄에 헤더가 여러 개면 x 좌표로 열을 나눕니다. 금액은 `Current`/`YTD` 라벨과의 위치로 구분하고, `TOTAL GROSS ... NET PAY` 요약표를 읽은 뒤 `총급여 − 세금 − 공제 = 실수령액`을 검증합니다.

테스트는 코드로 만든 가짜 명세서(`FakePaystubPdf`)를 씁니다. **실제 명세서 레이아웃은 아직 검증하지 않았습니다.** 내 명세서로 맞춰보려면 로컬에서 아래 도구로 단어 위치를 출력해 보고 헤더 목록이나 규칙을 고치면 됩니다.

```bash
./mvnw -q -pl parser exec:java \
  -Dexec.mainClass=io.github.davidk9411.paystub.parser.LayoutDump \
  -Dexec.args="/path/to/my-stub.pdf"
```

출력에는 개인정보가 들어 있으니 이슈, PR, 외부 서비스에 붙여넣지 마세요.

## 개인정보 보호

- 실제 명세서는 커밋하지 않습니다. `.gitignore`가 `*.pdf`와 `samples/`를 막습니다(테스트 리소스 제외).
- 파서는 섹션 헤더 위(이름, 주소, 직원 번호)를 읽지 않고, 금액과 항목명만 저장합니다.
- S3 객체는 항상 서버 측 암호화하고, 파싱이 끝나면 원본을 지웁니다.
- 로그에는 업로드 id와 상태만 남기고 금액은 남기지 않습니다.
- 웹은 로그인과 CSRF가 필요하고, api는 클러스터 내부(ClusterIP)에만 노출하는 것을 전제로 합니다.

## 직접 해볼 DevOps 과제

앱 코드만 들어 있습니다. 아래는 직접 만들어 볼 부분입니다.

- [ ] 모듈별 `Dockerfile` (멀티 스테이지, JRE 25, non-root 사용자, 또는 `spring-boot:build-image`)
- [ ] GitHub Actions: `./mvnw verify` → 이미지 빌드 → ECR 푸시 (OIDC로 AWS 인증)
- [ ] Terraform: VPC, EKS, RDS(PostgreSQL), S3(퍼블릭 차단, 수명 주기 규칙), SQS + DLQ, ECR, KMS
- [ ] EKS Pod Identity로 api/worker에 S3, SQS 권한 부여 (최소 권한)
- [ ] Helm 차트와 Argo CD로 GitOps 배포
- [ ] 워커를 KEDA로 SQS 큐 길이에 맞춰 오토스케일
- [ ] Ingress(ALB) + HTTPS, `COOKIE_SECURE=true`, NetworkPolicy로 api 접근 제한
- [ ] 관측성: Micrometer/OpenTelemetry → Prometheus, Grafana
- [ ] DB 마이그레이션 순서: api보다 worker가 먼저 뜨면 스키마 검증에 실패하므로 init container나 별도 Job으로 Flyway 실행

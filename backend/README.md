# ERP Backend

Spring Boot 3.5 / Java 17 / PostgreSQL 16 + Flyway. 설계: `../docs/` (API 계약은 `04-api-contract.md`).

## 실행
```sh
# 개발: DB만 compose로, 백엔드는 로컬 (local 프로파일, 빈 DB면 시드 생성)
docker compose up -d postgres            # 루트에서. 5432 사용 중이면 POSTGRES_PORT=5433 을 앞에 붙인다
./gradlew bootRun --args='--spring.profiles.active=local'   # POSTGRES_PORT를 바꿨다면 같은 값으로

# 데모: 전체 (docker 프로파일)
docker compose up --build                # 루트에서

# 테스트 (Docker 필요: Testcontainers PostgreSQL)
./gradlew test
```
- API: http://localhost:8080/api · Swagger UI: http://localhost:8080/swagger-ui.html
- JWT 비밀키는 `JWT_SECRET` 환경변수(32바이트 이상). **실제 배포 시 필수** — 공통 설정엔 기본값이 없어 미설정 시 기동 실패한다. 개발용 키는 `local` 프로파일(`bootRun`은 프로파일 미지정 시 local)과 테스트에만, compose 데모 키는 `docker-compose.yml`에만 있다(공개 저장소의 키이므로 배포에 쓰지 말 것)

## 시드 계정
| username | password | role |
|---|---|---|
| admin | admin1234 | ADMIN |
| purchase | purchase1234 | PURCHASE |
| sales | sales1234 | SALES |
| warehouse | warehouse1234 | WAREHOUSE |

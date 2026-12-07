# ERP Backend

Spring Boot 3.5 / Java 17 / H2(in-memory). API 명세: `../docs/api-contract.md`

## 실행
```sh
./gradlew bootRun   # http://localhost:8080/api
./gradlew test
```
H2 메모리 DB라 재시작 시 시드 데이터로 초기화됩니다.

## 시드 계정
| username | password | role |
|---|---|---|
| admin | admin1234 | ADMIN |
| staff | staff1234 | STAFF |

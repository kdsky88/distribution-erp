# 실행

Node.js 22에서 실행합니다. 백엔드는 포트 8080에서 실행합니다.

```sh
npm ci
npm run dev
```

브라우저에서 http://localhost:5173 을 엽니다.

## 소스 구조

- `src/pages/{auth,dashboard,master,purchase,sales,inventory,system}/` — 라우트별 화면
- `src/components/{master,orders,documents}/` — 여러 화면에서 공유하는 기준정보·주문·전표 UI
- `src/auth/` — 인증 상태, 권한표와 라우트 가드
- `src/api/` — API 타입, HTTP 클라이언트와 서비스별 조회
- `e2e/` — Playwright 시나리오와 데이터 준비 및 공통 흐름

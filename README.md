# 문해력 레벨 테스트

React + FastAPI + SQLite로 만든 수업용 LLM 문제 생성 앱입니다. 학생이 로그인하고 나이/학년을 입력하면, 분야별 문제를 풀면서 난이도가 조금씩 올라가거나 내려갑니다.

## 실행

```bash
uv sync
uv run uvicorn backend.main:app --reload --host 127.0.0.1 --port 8000
```

다른 터미널에서:

```bash
cd frontend
npm install
npm run dev
```

브라우저에서 `http://127.0.0.1:5173`을 엽니다.

## 코드 흐름

- `backend/main.py`: 로그인, SQLite 저장, 난이도 계산, LLM 문제 생성, 정답 제출을 담당합니다.
- `openai_codex_auth.py`: 이미 인증된 Codex 기반 LLM 호출을 담당합니다.
- `frontend/src/App.jsx`: 로그인 화면, 문제 생성 화면, 정답 제출, 기록 화면을 담당합니다.
- `frontend/src/api.js`: React가 FastAPI로 요청을 보내는 공통 함수입니다.

## 수업에서 설명하기 좋은 포인트

1. React는 사용자가 보는 화면 상태를 관리합니다.
2. FastAPI는 데이터를 저장하고 LLM에게 문제 생성을 요청합니다.
3. SQLite는 학생별 기록과 분야별 난이도를 계속 저장합니다.
4. 문제를 2번 연속 맞히면 난이도가 올라가고, 2번 연속 틀리면 내려갑니다.

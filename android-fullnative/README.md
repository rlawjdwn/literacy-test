# Agent Edu Full Native (백엔드 없이)

로컬 백엔드(FastAPI)를 켜지 않고, **앱이 직접 ChatGPT(Codex) 로그인 → LLM 호출**을 하는 버전입니다.
`openai_codex_auth.py` 의 OAuth(PKCE) 로그인과 Responses API 스트리밍 호출을 Kotlin 으로 옮겼습니다.

기존 `../android/`(WebView), `../android-native/`(네이티브 UI + 로컬 백엔드) 는 그대로 두고,
이 폴더는 별도의 Gradle 프로젝트입니다.

## 왜 백엔드가 필요 없나

`openai_codex_auth.py` 는 서버 전용이 아니라 **표준 OAuth 2.0 + HTTPS 호출**입니다:

1. PKCE 생성 → `auth.openai.com/oauth/authorize` 에서 ChatGPT 로그인
2. `http://localhost:1455/auth/callback?code=...` 로 리다이렉트되는 code 를 앱 내부 루프백 서버가 수신
3. `oauth/token` 에서 access/refresh 토큰 교환 → 기기에 저장
4. 그 토큰을 Bearer 로 `chatgpt.com/backend-api/codex/responses` 스트리밍 호출

이 4단계를 앱이 직접 하므로 로컬 서버가 필요 없습니다.

## 🚧 지금은 1단계 (검증용)

이 엔드포인트(`chatgpt.com/backend-api/codex`)는 **비공식**이라, 앱에서 호출할 때 필요한
**헤더가 정확해야** 통과합니다. 그리고 개발 머신에서는 이걸 테스트할 수 없어서,
먼저 **"로그인 → 테스트 요청 한 번"** 만 되는 얇은 화면으로 기기에서 검증합니다.

- ✅ ChatGPT 로 로그인 (커스텀 탭 + 루프백 서버)
- ✅ 프롬프트 입력 → `responses` 스트리밍 호출 → 응답 표시

**이 호출이 기기에서 성공하면** → 2단계에서 나머지를 붙입니다.

## 2단계 (검증 성공 후 예정)

- 난이도 계산·연속정답 승급, 문제/기록 로컬 저장(Room)
- 문제 생성 / 소크라틱 피드백 / 이론집 프롬프트 (backend/main.py 로직 이식)
- 승인 게이트 제거 → 기기 내 프로필(이름/나이/학년)
- android-native 의 3탭 UI(학습/이론집/기록) 재사용

## 구조 (1단계)

```text
app/src/main/java/com/agentedu/fullnative/
  MainActivity.kt
  codex/
    CodexAuth.kt        PKCE + authorize URL + 토큰 교환/리프레시 + account_id 디코드
    LoopbackServer.kt   localhost:1455 로 오는 리다이렉트 code 수신
    TokenStore.kt       토큰 저장(SharedPreferences)
    CodexClient.kt      responses 스트리밍 호출 (SSE 파싱) + 토큰 자동 리프레시
  ui/
    LoginTestViewModel.kt
    LoginTestScreen.kt
    theme/Theme.kt
```

## 실행

Android Studio 로 `android-fullnative/` 폴더를 열고 Run.
**백엔드/프론트 모두 켤 필요 없습니다.**

1. 앱 실행 → **ChatGPT 로 로그인** → 브라우저에서 로그인 완료 → 앱으로 복귀(로그인됨 표시)
2. 프롬프트 확인 후 **요청 보내기** → 응답이 뜨면 1단계 성공 ✅

## 호출이 실패하면 (헤더 조정 포인트)

`CodexClient.chat()` 의 요청 헤더를 조정해야 할 수 있습니다:

- `originator` 값 (현재 `codex_cli_rs`)
- `chatgpt-account-id` (JWT 에서 자동 추출해 첨부 중)
- 필요 시 `OpenAI-Beta`, `session_id`, `User-Agent` 추가

실패 시 나오는 **HTTP 상태코드 + 에러 본문**을 알려주시면 헤더를 맞추겠습니다.

## 참고 / 주의

- 이 방식은 비공식 엔드포인트에 의존하므로 OpenAI 쪽 변경에 취약합니다(학습/개인용).
- 토큰은 사용자 본인 것이며 기기 로컬(SharedPreferences)에만 저장됩니다.

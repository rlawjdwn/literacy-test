# Agent Edu Full Native

FastAPI나 React 서버 없이 Android 기기에서 실행되는 Kotlin + Jetpack Compose 학습 앱입니다.

첫 실행에서 학습자의 나이와 학습 단계(초등·중등·고등·대학·현업)를 입력하면 앱이 시작 난이도를 계산합니다. 회원가입과 관리자 승인 과정은 없습니다. 문제, 답안, 난이도, 이론집은 Room 데이터베이스에 로컬 저장됩니다.

AI 문제와 피드백 생성에는 사용자가 직접 연결한 ChatGPT(Codex) 로그인을 사용합니다. 이름·나이·학교 정보는 AI 요청에 포함하지 않고, 기기에서 계산한 난이도 단계만 전달합니다.

## 주요 기능

- 기기 내 학습자 프로필과 맞춤 시작 난이도
- 문해력·용어 문제 생성 및 미완료 문제 이어 풀기
- 선택 이유 작성, 채점, 소크라틱 피드백
- 2회 연속 정답·오답에 따른 18단계 난이도 조정
- 오늘 미션과 종합 복습 테스트
- 분야별 진도, 전체 정답률, 최근 풀이 기록
- 오늘 풀이 기반 이론집 생성과 Android 공유 시트
- Room 기반 로컬 저장과 작성 중 답안 복구
- 네트워크 실패 시 기기에 준비된 문제·피드백 사용
- Android Keystore를 이용한 OAuth 토큰 암호화
- 토큰·프로필·학습 DB의 Android 백업 제외

## 앱 흐름

1. 이름 또는 별명(선택), 나이, 현재 학습 단계를 입력합니다.
2. ChatGPT 계정을 연결합니다.
3. 분야와 문제 유형을 고르고 문제를 생성합니다.
4. 선택지와 선택한 이유를 제출합니다.
5. 피드백을 확인하고 다음 문제를 풉니다.
6. 이론집과 기록 탭에서 로컬 학습 결과를 확인합니다.

## 구조

```text
app/src/main/java/com/agentedu/fullnative/
  AppContainer.kt
  MainActivity.kt
  codex/       OAuth, 토큰 저장, 스트리밍 LLM 클라이언트
  data/        프로필·임시답안 저장, 학습 Repository
  data/local/  Room 엔티티, DAO, 데이터베이스
  domain/      난이도와 연속 정답·오답 규칙
  llm/         교체 가능한 LlmGateway
  model/       화면과 도메인 모델
  ui/          프로필, 학습, 이론집, 기록, 설정 화면
```

## 빌드

Android Studio에서 `android-fullnative/`를 열고 실행합니다. 백엔드와 프론트엔드는 필요하지 않습니다.

CLI에서는 Android SDK와 Gradle이 준비된 환경에서 다음을 실행합니다.

```bash
gradle testDebugUnitTest assembleDebug
```

현재 버전은 `0.2.0`(`versionCode 2`)입니다.

## 주의

- 현재 ChatGPT 연결은 `chatgpt.com/backend-api/codex` 엔드포인트에 의존하므로 외부 변경의 영향을 받을 수 있습니다. 호출부를 `LlmGateway`로 격리해 이후 다른 구현으로 교체할 수 있게 했습니다.
- 공식 OpenAI API 키를 APK에 넣지 않습니다.
- 다중 기기 동기화, 관리자 계정, 회원가입 기능은 의도적으로 포함하지 않습니다.

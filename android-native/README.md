# Agent Edu Android Native (Compose)

기존 React 웹앱을 Android **네이티브 UI**(Kotlin + Jetpack Compose)로 다시 구현한 앱입니다.
WebView 를 쓰지 않고, FastAPI 백엔드의 REST API 를 직접 호출합니다.

기존 `../android/` 폴더의 WebView 앱은 그대로 두고, 이 폴더는 별도의 Gradle 프로젝트입니다.

## 무엇이 바뀌었나

| | `android/` (WebView) | `android-native/` (이 폴더) |
|---|---|---|
| UI | React 화면을 WebView 로 로드 | Compose 로 직접 그림 |
| 언어 | Java | Kotlin |
| 서버 통신 | React 가 담당 | 앱이 Retrofit 으로 직접 호출 |
| 백엔드 | FastAPI (공유) | FastAPI (공유, 변경 없음) |

## 아키텍처

```text
app/src/main/java/com/agentedu/nativeapp/
  MainActivity.kt            앱 진입점 (Compose setContent + edge-to-edge)
  data/
    Models.kt                API 요청/응답 데이터 클래스
    EduApi.kt                Retrofit 인터페이스
    EduRepository.kt         Retrofit/OkHttp 구성 + 토큰 자동 첨부 + 에러 파싱
    TokenStore.kt            로그인 토큰 저장 (SharedPreferences)
  ui/
    EduViewModel.kt          화면 상태(UiState) + 모든 동작
    AppRoot.kt               분기 + 하단 탭 스캐폴드(상단바/네비/스낵바/전환)
    AuthScreen.kt            로그인·회원가입
    StudyScreen.kt           [학습 탭] 오늘 미션 + 문제 만들기 + 풀이
    TheoryScreen.kt          [이론집 탭] 이론집 생성 + 공유/저장
    HistoryScreen.kt         [기록 탭] 지표 + 분야별 난이도 + 최근 풀이
    QuizPanel.kt             문제·선택지·이유·소크라틱 피드백(등장 애니메이션)
    Components.kt            공용 UI 조각
    theme/Theme.kt           Material3 색상 (라이트/다크)
  res/
    mipmap*/ic_launcher*     앱 아이콘(적응형 + 레거시 폴백, 펼친 책 글리프)
    drawable/ic_launcher_*   적응형 아이콘 전경/배경 벡터
```

상태 흐름은 React 의 `App.jsx` 와 1:1 로 대응합니다.
`ViewModel` 이 `StateFlow<UiState>` 를 들고, 화면은 이 상태를 구독해 다시 그립니다.

## 화면 구성 (모바일 하단 탭)

- **학습**: 오늘 미션(진행바), 분야 칩/직접 입력, 문해력·용어 모드, 문제 생성·이어풀기, 선택+이유 제출 → 소크라틱 피드백
- **이론집**: 오늘 푼 문제 기반 이론집 생성/재생성, 시스템 공유 시트로 저장/전송(웹의 TXT 다운로드 대체)
- **기록**: 기준 난이도·정답률 등 지표, 분야별 현재 난이도, 최근 풀이 목록

공통: 상단 CenterAlignedTopAppBar(제목 + 로그아웃), 오류는 스낵바, 탭 전환은 Crossfade, edge-to-edge + 라이트/다크 테마, 앱 아이콘 포함.

## 구현 완료

- 로그인 / 회원가입 / 승인 대기 + 토큰 세션 복구
- 분야 선택·모드·문제 생성·이어풀기·소크라틱 피드백
- 이론집 생성 및 공유/저장
- 지표·오늘 미션·기록, 종합 복습 테스트
- 하단 탭 네비게이션, 스낵바, 화면 전환 애니메이션, edge-to-edge, 앱 아이콘

## 남은 후보 (선택)

- 이론집을 실제 `.txt` 파일로 다운로드(MediaStore) — 지금은 공유 시트로 대체
- 화면별 세부 애니메이션, 접근성 라벨 보강, 위젯/알림

## 개발 서버 연결

에뮬레이터에서 로컬 Mac 서버는 특수 주소 `10.0.2.2` 로 접근합니다.

백엔드 (프로젝트 루트에서):

```bash
uv run uvicorn backend.main:app --reload --host 0.0.0.0 --port 8000
```

앱 기본 API 주소는 `http://10.0.2.2:8000` 입니다. (`app/build.gradle` 의 `apiBaseUrl`)

> 프론트엔드(React) 개발 서버는 이 네이티브 앱에는 필요 없습니다. 앱이 백엔드에 직접 붙습니다.

## 빌드 / 실행

Android Studio 로 `android-native/` 폴더를 열면 Gradle 래퍼/SDK 를 자동으로 잡습니다. (가장 쉬움)

또는 CLI (Android SDK + Gradle 설치 후):

```bash
cd android-native
gradle assembleDebug
# 에뮬레이터/기기에 설치
gradle installDebug
```

배포 API 주소로 빌드:

```bash
gradle assembleDebug -PapiBaseUrl=https://your-api.example.com
```

> 참고: 실기기(에뮬레이터 아님)로 테스트할 때는 `10.0.2.2` 대신 Mac 의 LAN IP 를 쓰고
> HTTPS 를 권장합니다. 평문(HTTP) 허용은 `res/xml/network_security_config.xml` 에서 개발용으로만 열려 있습니다.

## 운영 배포 메모

- 실제 배포는 HTTPS 주소를 사용합니다.
- OpenAI 키나 서버 비밀키는 앱에 넣지 않습니다. 중요한 로직은 백엔드에 둡니다.
- 승인 여부는 기존 백엔드의 `users.status` 에서 계속 검사합니다.

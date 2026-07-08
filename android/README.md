# Agent Edu Android WebView

기존 React 웹앱을 Android WebView로 여는 얇은 앱입니다. Python 백엔드와 React 프론트엔드는 기존 폴더를 그대로 사용합니다.

## 구조

```text
android/
  settings.gradle
  build.gradle
  app/
    build.gradle
    src/main/
      AndroidManifest.xml
      java/com/agentedu/webview/MainActivity.java
```

## 개발 서버 연결

에뮬레이터에서 로컬 Mac의 개발 서버에 붙을 때는 Android 에뮬레이터 특수 주소인 `10.0.2.2`를 씁니다.

백엔드:

```bash
uv run uvicorn backend.main:app --reload --host 0.0.0.0 --port 8000
```

프론트엔드:

```bash
cd frontend
VITE_API_URL=http://10.0.2.2:8000 npm run dev -- --host 0.0.0.0 --port 5173
```

Android 앱 기본 WebView URL은 `http://10.0.2.2:5173`입니다.

## 빌드

Android SDK와 Gradle이 설치된 뒤 `android/` 폴더에서 실행합니다.

```bash
gradle assembleDebug
```

웹앱 주소를 배포 주소로 바꾸어 빌드하려면:

```bash
gradle assembleDebug -PwebAppUrl=https://your-web-app.example.com
```

## 운영 배포 메모

- 실제 배포는 HTTPS 주소를 사용합니다.
- OpenAI 키나 서버 비밀키는 Android 앱에 넣지 않습니다.
- 승인 여부는 기존 백엔드의 `users.status`에서 계속 검사합니다.
- Android 앱은 화면을 여는 클라이언트이고, 중요한 로직은 백엔드에 둡니다.

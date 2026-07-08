# Android 앱 빌드 도구 설치 가이드

이 문서는 `android/` 폴더의 WebView 앱을 빌드해서 Android 폰에 설치하기 위한 준비 절차입니다.

현재 프로젝트는 기존 구조를 그대로 씁니다.

```text
backend/   Python FastAPI 서버
frontend/  React 웹앱
android/   React 웹앱을 여는 Android WebView 앱
```

## 필요한 것

Android 앱을 빌드하고 폰에 설치하려면 아래 도구가 필요합니다.

```text
JDK 17
Android SDK
Android SDK Platform Tools(adb)
Gradle 또는 Android Studio의 Gradle 빌드 기능
```

이 프로젝트의 Android Gradle Plugin은 8.x 계열이므로 JDK 17이 필요합니다.

## 추천 방식: Android Studio 설치

처음에는 Android Studio를 설치하는 방식이 가장 쉽습니다. Android Studio가 Android SDK, SDK Manager, 빌드 도구, 에뮬레이터 관리를 한 번에 처리해 줍니다.

### 1. Android Studio 설치

공식 다운로드 페이지:

```text
https://developer.android.com/studio
```

설치 후 Android Studio를 처음 실행하면 Setup Wizard가 뜹니다. 기본값으로 진행하면 보통 아래 항목들이 설치됩니다.

```text
Android SDK
Android SDK Platform Tools
Android SDK Build Tools
Android Emulator
```

### 2. JDK 확인

Android Studio 안에서 빌드하면 내장 JDK를 사용할 수 있습니다.

터미널에서 직접 `gradle assembleDebug`를 실행하려면 별도 JDK 17이 필요할 수 있습니다.

Homebrew가 있다면:

```bash
brew install --cask temurin@17
```

설치 확인:

```bash
java -version
```

`17`이 보이면 됩니다.

### 3. Android Studio에서 프로젝트 열기

Android Studio에서 이 폴더를 엽니다.

```text
/Users/jinyoungkim/Desktop/codes/agent_edu/android
```

열고 나면 Gradle Sync가 실행됩니다. Sync가 끝나면 `Build > Build Bundle(s) / APK(s) > Build APK(s)`로 APK를 만들 수 있습니다.

생성 위치는 보통:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

## CLI 방식

Android Studio 없이 터미널로만 빌드하려면 Android SDK command-line tools를 직접 설치해야 합니다.

공식 안내:

```text
https://developer.android.com/tools/sdkmanager
```

macOS 기준 예시는 아래와 같습니다.

### 1. JDK 17 설치

```bash
brew install --cask temurin@17
java -version
```

### 2. Gradle 설치

현재 `android/` 프로젝트에는 Gradle Wrapper가 없으므로, 터미널 빌드를 하려면 Gradle을 설치합니다.

```bash
brew install gradle
gradle --version
```

### 3. Android SDK 설치

가장 쉬운 CLI 설치 방법도 Android Studio를 한 번 설치해서 SDK를 준비하는 것입니다.

Android Studio 없이 직접 설치하려면 공식 페이지에서 `Command line tools only` 항목을 받아서 Android SDK 폴더를 구성해야 합니다.

권장 SDK 위치:

```text
/Users/jinyoungkim/Library/Android/sdk
```

설치 후 `~/.zshrc`에 추가합니다.

```bash
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
```

터미널을 새로 열거나 아래를 실행합니다.

```bash
source ~/.zshrc
```

### 4. SDK 패키지 설치

`sdkmanager`가 잡힌 뒤 필요한 패키지를 설치합니다.

```bash
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
sdkmanager --licenses
```

설치 확인:

```bash
adb version
sdkmanager --list_installed
```

## 개발 서버 실행

Android 앱은 WebView로 웹 프론트를 엽니다. 그래서 먼저 기존 서버를 실행해야 합니다.

에뮬레이터에서 테스트할 때:

```bash
uv run uvicorn backend.main:app --reload --host 0.0.0.0 --port 8000
```

```bash
cd frontend
VITE_API_URL=http://10.0.2.2:8000 npm run dev -- --host 0.0.0.0 --port 5173
```

`10.0.2.2`는 Android 에뮬레이터에서 내 Mac을 가리키는 특수 주소입니다.

실제 Android 폰에서 테스트할 때는 `10.0.2.2`를 쓰지 않습니다. 같은 와이파이에 연결한 뒤 Mac의 내부 IP를 사용합니다.

Mac 내부 IP 확인:

```bash
ipconfig getifaddr en0
```

예를 들어 Mac IP가 `192.168.0.12`라면:

```bash
uv run uvicorn backend.main:app --reload --host 0.0.0.0 --port 8000
```

```bash
cd frontend
VITE_API_URL=http://192.168.0.12:8000 npm run dev -- --host 0.0.0.0 --port 5173
```

## APK 빌드

에뮬레이터용 기본 주소는 이미 `http://10.0.2.2:5173`로 설정되어 있습니다.

```bash
cd android
gradle assembleDebug
```

실제 폰에서 Mac 내부 IP로 테스트하려면 WebView URL을 빌드 시점에 바꿉니다.

```bash
cd android
gradle assembleDebug -PwebAppUrl=http://192.168.0.12:5173
```

APK 위치:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

## Android 폰에 설치

폰에서 먼저 설정합니다.

```text
설정 > 휴대전화 정보 > 빌드 번호 7번 터치
설정 > 개발자 옵션 > USB 디버깅 켜기
```

폰을 USB로 연결한 뒤:

```bash
adb devices
```

폰 화면에 USB 디버깅 허용 팝업이 뜨면 허용합니다.

APK 설치:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

설치 후 앱 목록에서 `문해력 레벨 테스트`를 실행합니다.

## 운영 배포할 때

실제 사용자에게 배포할 때는 로컬 IP가 아니라 HTTPS 주소를 사용해야 합니다.

```bash
cd android
gradle assembleRelease -PwebAppUrl=https://your-domain.com
```

중요한 보안 원칙:

```text
OpenAI API Key는 Android 앱에 넣지 않기
서버 비밀키도 Android 앱에 넣지 않기
사용자 승인 여부는 백엔드 DB의 users.status로 검사하기
실제 배포 주소는 HTTPS 사용하기
```

## 공식 문서

- Android Studio 다운로드: https://developer.android.com/studio
- sdkmanager: https://developer.android.com/tools/sdkmanager
- Android 빌드의 Java/JDK 버전: https://developer.android.com/build/jdks

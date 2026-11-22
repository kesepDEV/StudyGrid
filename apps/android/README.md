# StudyGrid 2.0 Android

`app.studygrid` · versionCode 7 · Android 8.0 이상 · target SDK 35 · Kotlin / Compose

## 빌드와 설치

Android Studio에서 이 폴더를 연다. 명령줄에서는 JDK 17과 Android SDK Platform 35, Build Tools 35.0.0을 사용한다. `ANDROID_HOME` 또는 `local.properties`의 `sdk.dir`로 SDK를 지정한다. 첫 빌드는 Gradle과 의존성을 다운로드한다.

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w app.studygrid.test/app.studygrid.ReliabilityProbe
```

macOS와 Linux에서는 `bash gradlew`로 같은 작업을 실행한다. 같은 서명으로 배포한 1.9 APK 위에 업데이트 설치하면 기존 SQLite, 과목과 계획이 유지된다. 다른 서명으로 빌드한 APK가 설치돼 있으면 기존 서명 키로 다시 빌드해야 한다. 기본 타이머, 계획, 5분 그리드, 분석은 로컬에서 작동한다.

## 집중 알림

기록에서 과목을 고르고 집중을 시작한다. Android 13 이상에서는 첫 세션의 안내에서 알림을 허용하면 잠금 화면과 알림창에서 사용할 수 있다. 일시정지·재개·종료 버튼은 설정 → 연동 서비스 → 집중 알림에서 조정한다. 같은 부팅의 일반적인 프로세스 재생성에서는 단조 시계를 이어 쓴다. 시스템이 사용자 중지 시각을 알려주면 다음 실행에서 그 시각까지 복구해 일시정지한다. 재부팅으로 단조 시계가 초기화되면 마지막으로 확정된 구간을 복구한다.

## Spotify

1. 기기에 공식 Spotify 앱을 설치하고 로그인한다. Spotify 개발자 대시보드에 Android SDK를 사용하는 앱을 등록한다.
2. Android 패키지 `app.studygrid`, 설치할 APK의 SHA-1, 리디렉션 URI `app.studygrid://spotify-callback`을 등록한다. 제공된 디버그 APK의 SHA-1은 `DB:14:34:5E:7C:AE:96:4E:19:42:15:06:5C:36:63:DF:6F:D3:7A:73`이다. 직접 서명한 APK는 해당 키의 지문을 사용한다.
3. StudyGrid 설정 → 연동 서비스 → Spotify 앱 등록 설정에서 공개 Client ID를 저장한다. 빌드 시 `local.properties`의 `spotify.clientId`로 기본값을 지정해도 된다. Spotify 연결을 누르고 기기의 인증 화면에서 승인한다. 개발 모드라면 사용하는 계정에 앱 접근 권한이 필요하다.

재생 정보와 제어는 기기의 Spotify 앱이 제공한다. 곡 이동 가능 여부는 Spotify가 전달한 재생 제한을 따른다. 앱 연결 해제는 StudyGrid의 세션을 닫는다. 서비스 차원의 기존 동의는 Spotify 계정의 앱 관리에서 철회할 수 있다. [공식 Android SDK](https://developer.spotify.com/documentation/android/tutorials/getting-started) · [서명 지문](https://developer.spotify.com/documentation/android/tutorials/application-fingerprints)

## Google Calendar

1. Google Cloud 프로젝트에서 Google Calendar API를 활성화한다. OAuth 동의 화면을 구성하고 테스트 모드이면 사용할 Google 계정을 테스트 사용자로 등록한다.
2. Android 유형 OAuth 클라이언트에 `app.studygrid`와 위의 설치 APK SHA-1을 등록한다. Google Play 서비스가 있는 기기에서 설정 → 연동 서비스 → Google 계정 연결을 선택한다.
3. 캘린더 목록 및 일정 읽기 권한에 동의한 뒤 표시할 캘린더를 선택한다. 기록 화면에서 일정을 누르면 상세 정보를 볼 수 있고 겹친 칸은 길게 눌러 학습 기록을 편집한다. 연결을 해제하면 기기에 보관된 캘린더 선택과 일정 캐시가 정리된다. Google 계정의 타사 연결 메뉴에서 서버 측 동의를 철회할 수 있다.

요청 범위는 `calendar.calendarlist.readonly`와 `calendar.events.readonly`다. APK에 Client Secret을 입력할 필요가 없다. [Android 사용자 승인](https://developer.android.com/identity/authorization) · [일정 목록](https://developers.google.com/workspace/calendar/api/v3/reference/events/list)

## Galaxy 잠금 화면

Android 16 이상에서는 표준 진행 중 알림의 승격을 요청한다. 지원하는 Galaxy에서는 시스템 설정의 앱 알림, 잠금 화면 알림, 실시간 알림을 활성화한 뒤 실제 기기 잠금 화면에서 확인한다. [Android Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update) · [삼성 Now Bar 지원 안내](https://www.samsung.com/uk/support/mobile-devices/how-to-use-the-now-bar-on-the-lock-screen-of-your-samsung-galaxy-device/)

## 소스 구성

`FocusService`와 앱 화면은 같은 `GridViewModel`과 SQLite 트랜잭션을 사용한다. 확정된 집중 구간은 날짜와 5분 경계에서 분할해 집계한다. `SpotifyLink`는 App Remote 구독을 관리하고 `CalendarApi`와 `CalendarLink`는 읽기 전용 API 요청, 승인, 기기 캐시를 담당한다. 시스템 알림과 캘린더 예시 이미지는 검수 패키지에 있다. 기본 APK에는 검수용 일정이나 테스트 계정이 들어 있지 않다.

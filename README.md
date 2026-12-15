# StudyGrid

5분으로 쌓아가는 나만의 공부 기록. 독자적으로 작성한 PWA, Android 네이티브 앱, iPad 네이티브 앱입니다. 기존 상용 앱의 소스, 이미지, 로고, 브랜드를 사용하지 않았습니다.

## 구성

```text
apps/
  web/       Next.js App Router · React · TypeScript · 설치형 PWA (Vercel: stdgrid.vercel.app)
  android/   Kotlin · Jetpack Compose · Android 8.0 이상
  ios/       SwiftUI · iPadOS 18 이상 · XcodeGen (project.yml) · SideStore로 설치
shared/      세 앱이 함께 쓰는 동기화·백업 로직 (sync.js, backup.js)
supabase/    마이그레이션과 Edge Functions
docs/        단계별 설계·검수 기록
.github/workflows/
  check.yml  웹 테스트·빌드, Android 테스트·APK
  ios.yml    iPad IPA 빌드, 시뮬레이터 스크린샷
```

## 버전

세 앱은 같은 버전 번호를 씁니다. 버전을 올릴 때 함께 바꿉니다.

- 웹: `apps/web/app/page.tsx`의 설정 화면 표기, `apps/web/package.json`
- Android: `apps/android/app/build.gradle.kts`의 `versionName`, `versionCode` (자동 업데이트는 `versionCode`로 판단)
- iPad: `apps/ios/project.yml`의 `MARKETING_VERSION`, `CURRENT_PROJECT_VERSION`

## CI가 쓰는 브랜치

CI가 매번 강제로 덮어쓰는 결과물 브랜치입니다. 지우거나 직접 커밋하지 마세요.

- `apk-builds`: main의 최신 Android APK
- `ios-builds`: main의 최신 iPad IPA
- `ui-shots`: Android UI 스크린샷
- `ios-shots`: iPad 시뮬레이터 스크린샷

main에 푸시하면 Android APK가 앱 내 자동 업데이트(`supabase/functions/app-release`)로도 배포됩니다.

## 단계별 기록

[Phase 1](docs/PHASE-1.md) · [2.1 로그인](docs/PHASE-2.1-AUTH.md) · [2.2 연동·검수](docs/RELEASE-2.2.md) · [2.3 백업](docs/BACKUP-2.3.md) · [2.3 캘린더](docs/CALENDAR-2.3.md) · [검증 기록](docs/VERIFICATION.md)

아래 내용은 처음 MVP(0.1.0) 기준 설명입니다. 이후 기능은 위 기록과 PR을 참고하세요.

## 구현한 기능

- 하루 24시간 × 시간당 12칸 = 288칸, 한 칸 5분
- 날짜 이동, 과목 선택·추가, 색상 분류, 지우개
- 웹은 클릭·마우스 드래그·터치·키보드, Android는 탭으로 기록
- 시작 시각을 저장하는 집중 타이머: 앱 재실행 후에도 경과 시간 복원
- 하루·최근 7일·최근 30일 과목별 학습 시간 통계
- Supabase 이메일 회원가입·로그인·로그아웃
- 수동 및 앱이 열려 있을 때 30초 간격 동기화, 오프라인 수정 보관
- 게스트/계정별로 분리한 기기 저장
- 웹 기록 JSON 내보내기
- 웹 매니페스트, 서비스 워커, PNG 설치 아이콘, 반응형 UI
- 빛이 비치는 반투명 패널과 부드러운 보라·청록 계열의 독자적인 글래스 디자인

## 웹 실행

Node.js 22 LTS 이상을 설치하고 저장소 루트에서 실행합니다.

```powershell
npm ci
npm run dev
```

브라우저: http://localhost:3000

Supabase 설정 없이도 게스트 모드에서 시간 기록·과목·타이머·통계를 사용할 수 있습니다.

배포 빌드와 로컬 미리보기:

```powershell
npm test
npm run build
npm run preview -w apps/web
```

정적 배포 결과물은 `apps/web/out`입니다. 이 폴더를 HTTPS 정적 호스팅에 올리면 됩니다. `next start` 대신 포함된 미리보기 서버를 사용합니다. 개발 서버에는 서비스 워커를 등록하지 않습니다.

iPad에서는 HTTPS로 배포한 주소를 Safari에서 열고 **공유 → 홈 화면에 추가**를 선택합니다. Mac/PC는 지원 브라우저의 앱 설치 메뉴를 사용합니다. iPad에서 PC의 `localhost`를 열 수는 없습니다. LAN의 일반 HTTP 주소는 PWA 오프라인 기능을 사용할 수 없으므로 HTTPS 호스팅이 필요합니다.

## Android 실행 및 APK 생성

Android Studio에서 `apps/android`를 엽니다. JDK 17, Android SDK Platform 35, Build Tools 35.0.0이 필요합니다. Gradle Wrapper가 포함되어 있습니다.

```powershell
cd apps/android
Copy-Item local.properties.example local.properties
# local.properties의 sdk.dir을 실제 Android SDK 위치로 지정합니다.
.\gradlew.bat testDebugUnitTest assembleDebug
```

결과: `app/build/outputs/apk/debug/app-debug.apk`

USB 디버깅으로 연결한 기기에서는 `adb install -r app/build/outputs/apk/debug/app-debug.apk`로 설치할 수 있습니다. 전달된 APK는 개발용 디버그 서명이며 스토어 배포용 서명은 별도로 설정해야 합니다.

## Supabase 연결

1. 본인 Supabase 프로젝트를 준비합니다.
2. SQL Editor에서 `supabase/migrations/001_studygrid.sql` 전체를 한 번 실행합니다. 또는 Supabase CLI로 해당 마이그레이션을 적용합니다.
3. Authentication에서 이메일/비밀번호 가입을 활성화합니다. 이메일 확인을 켰다면 가입 후 인증 메일을 확인합니다. Auth의 Site URL은 실제 웹앱 주소로 설정합니다.
4. 웹: `apps/web/.env.example`을 `.env.local`로 복사하고 Project URL과 **anon 공개 키 또는 publishable 키**를 넣습니다. 개발 서버를 재시작하거나 다시 빌드합니다.
5. Android: `local.properties`의 `supabase.url`, `supabase.key`에 동일한 URL과 공개 키를 넣고 다시 빌드합니다.
6. 두 앱에서 같은 계정으로 로그인하고 동기화를 누릅니다.

**service_role 또는 secret 키는 클라이언트에 넣지 마세요.** 공개 키로 접근하더라도 RLS가 사용자별 데이터를 제한합니다. 웹과 Android 모두 Supabase Auth의 사용자 토큰으로 요청합니다. 비밀번호는 앱 데이터에 저장하지 않습니다. 세션 토큰은 웹에서는 Supabase 브라우저 저장소, Android에서는 앱 전용 저장 공간에 보관하며 Android 백업을 비활성화했습니다.

실제 프로젝트 주소와 키는 이 결과물에 포함하지 않았습니다. 따라서 전달 APK/PWA는 로컬 모드이고, 실제 서버 회원가입·로그인·기기 간 통합 테스트는 아직 실행하지 않았습니다. SQL은 테스트용 PostgreSQL에서 검증했습니다.

## 공통 데이터 규칙

`subjects`: `(user_id, id)`, 과목명, 색상. 기본 과목 ID는 `math`, `english`, `korean`으로 양쪽 앱에서 같습니다. 사용자 추가 과목 ID는 UUID입니다. 첫 MVP는 과목 추가만 지원하고 이름 변경·삭제는 지원하지 않습니다.

`cells`: `(user_id, day, slot)`이 유일한 키입니다. `day`는 기록 당시 기기 시간대의 `YYYY-MM-DD`, `slot`은 0~287입니다. `updated_at`은 Unix epoch 밀리초입니다. `subject=null`은 지워진 칸을 나타내는 tombstone입니다.

동기화는 과목 업로드 → 칸을 500개씩 `merge_cells`로 병합 → 서버 데이터를 1,000개씩 읽기 → 로컬에 병합하는 순서입니다. RPC는 호출자 권한으로 실행하며 RLS를 우회하지 않습니다. 같은 칸은 수정 시각이 더 큰 값만 채택합니다. 수정 시각이 같으면 먼저 서버에 저장된 값이 유지됩니다. 기기 시계가 크게 어긋나면 충돌 우선순위도 영향을 받으므로 자동 시각 설정을 권장합니다.

과목별 분 수 = 해당 과목으로 칠해진 유일한 칸 수 × 5입니다. 동일 칸을 여러 번 기록해도 중복 합산하지 않습니다.

타이머는 실제 시작·종료 시각 차이에서 **완료한 5분 블록 수만** 계산합니다. 예를 들어 09:02~09:13은 10분이며 09:00, 09:05 칸을 채웁니다. 5분 미만은 기록하지 않고, 남은 초는 다음 세션으로 이월하지 않습니다. 자정을 지나면 날짜를 나눠 저장합니다. 기존 칸과 겹치면 타이머 과목으로 교체합니다. 실행 중 타이머 자체는 기기별이며 서버에는 종료된 그리드 기록만 동기화합니다.

## 오프라인·현재 범위

- 웹은 localStorage, Android는 앱 전용 SharedPreferences에 JSON을 저장합니다. 이 초기 버전에는 Room/IndexedDB를 도입하지 않았습니다. 기록이 많아지면 저장소를 교체할 수 있도록 모델·저장 계층을 분리했습니다.
- PWA는 최초 온라인 방문으로 화면 자원이 캐시된 뒤 오프라인으로 이용합니다. 브라우저 저장 공간이 삭제되면 동기화하지 않은 로컬 기록은 없어집니다.
- 동기화는 폴링 방식입니다. Supabase Realtime 구독, Android 백그라운드 작업, 포그라운드 타이머 알림·위젯은 다음 단계입니다.
- 여러 기기에서 서로 다른 칸을 편집하는 것은 병합됩니다. 같은 칸을 동시에 수정하면 마지막 수정 시각 규칙을 따릅니다. 웹의 여러 탭에서 동시 편집하는 기능은 아직 지원하지 않습니다.
- 게스트 기록을 로그인 계정으로 자동 이전하지 않습니다. 로그아웃하면 원래 게스트 기록으로 돌아갑니다.
- 계정 복구·비밀번호 재설정, 기록 가져오기, 목표 설정, 과목 편집, 접근성 큰 칸 모드는 미구현입니다.
- Android 글래스는 반투명 그라데이션 패널로 구현했습니다. 웹의 backdrop blur나 Apple의 시스템 굴절 효과와 완전히 같은 렌더링은 아닙니다.
- 실제 Android 기기, iPad Safari, 설치 후 오프라인 동작은 추가 실기기 검증이 필요합니다.

## 검사

```powershell
npm test
npm run typecheck
npm run build
cd apps/android
.\gradlew.bat testDebugUnitTest assembleDebug
```

웹 모델 테스트: 288칸, 삭제 후 동기화, 자정 타이머, 날짜별 통계.

PostgreSQL 테스트: 실제 마이그레이션 적용, 사용자 간 읽기·쓰기 격리, 익명 RPC 차단, 최신 수정 유지, 삭제 유지, 잘못된 슬롯 차단. PGlite는 테스트에만 포함되고 앱 번들에는 들어가지 않습니다.

Android JUnit: 하루 총량, 삭제 우선순위, 자정 타이머, 슬롯 검증.

GitHub Actions는 웹 정적 파일과 Android APK를 각각 아티팩트로 생성합니다.

## 구현 참고

- [Next.js 공식 설치 문서](https://nextjs.org/docs/app/getting-started/installation)
- [Supabase Auth](https://supabase.com/docs/guides/auth)
- [Supabase 비밀번호 로그인](https://supabase.com/docs/reference/javascript/auth-signinwithpassword)
- [Android Compose 컴파일러 설정](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler)

서드파티 라이브러리는 각각의 라이선스를 따릅니다. Gradle Wrapper는 Gradle 공식 저장소에서 가져왔으며 Apache 2.0 라이선스를 따릅니다. 앱 UI·아이콘·제품 문구·기록 로직은 이 프로젝트용으로 작성했습니다.

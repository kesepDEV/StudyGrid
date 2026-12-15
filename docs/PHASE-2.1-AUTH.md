# StudyGrid 2.1 · Google 로그인과 Supabase 기반

## 배포와 인증 설정

- PWA는 Next.js App Router 정적 내보내기다. Vercel 프로젝트의 루트는 `apps/web`이다. Production 환경에 `NEXT_PUBLIC_SUPABASE_URL=https://qexmwbgaeoheojtwdqwc.supabase.co`와 `NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY`를 등록한다.
- Vercel에서 실제 프로덕션 주소를 선택해 Supabase Auth URL Configuration의 Site URL로 설정하고 `https://<production-host>/auth/callback`을 Redirect URLs에 추가한다. 로컬 테스트에는 `http://localhost:3000/auth/callback`을 별도로 추가한다. 요청에 적힌 `stdgird.vercel.app`은 점검 시 `DEPLOYMENT_NOT_FOUND`를 반환했다.
- Google Cloud 웹 OAuth 클라이언트의 승인된 리디렉션 URI에 `https://qexmwbgaeoheojtwdqwc.supabase.co/auth/v1/callback`을 등록한다. 해당 웹 클라이언트 ID와 Secret은 Supabase Google Provider에서 관리한다. 테스트 모드인 경우 Google 테스트 사용자 목록을 확인한다.
- Google Cloud의 Android OAuth 클라이언트에 패키지 `app.studygrid`와 설치 APK의 서명 SHA-1을 등록한다. 제공한 디버그 APK는 아래 서명 지문을 사용한다. Google Cloud의 웹 OAuth **Client ID**와 Supabase **publishable key**를 `apps/android/local.properties`의 `google.webClientId`, `supabase.publishableKey`에 넣고 `gradlew.bat assembleDebug`로 빌드한다. 다른 서명으로 배포하면 해당 APK의 SHA-1로 Android 클라이언트를 추가한다. Google Credential Manager가 발급한 ID 토큰의 대상은 웹 Client ID다. Google Calendar 승인과는 별개다.
- PWA는 브라우저의 Supabase SDK가 PKCE를 처리한다. 인증을 시작한 브라우저에서 콜백을 열어야 한다. 사용자의 실제 Google 계정으로 양쪽에서 승인한 뒤 두 클라이언트의 Supabase `user.id`를 비교한다. [Supabase Google OAuth](https://supabase.com/docs/guides/auth/social-sign-in/auth-google) · [PKCE](https://supabase.com/docs/guides/auth/sessions/pkce-flow)

## 데이터베이스 적용

제공한 디버그 APK의 공개 SHA-1은 `DB:14:34:5E:7C:AE:96:4E:19:42:15:06:5C:36:63:DF:6F:D3:7A:73`이다.

Supabase SQL Editor에서 `supabase/migrations/20261123000100_studygrid_auth_foundation.sql` 전체를 실행한다. CLI로 관리하는 경우 먼저 기존 `001`의 적용 이력을 확인하고 `supabase link --project-ref qexmwbgaeoheojtwdqwc`, `supabase db push --dry-run`, `supabase db push` 순서로 진행한다. 기존 초기 마이그레이션이 이미 SQL Editor로 적용된 프로젝트에서는 그 SQL을 다시 실행하기 전에 원격 마이그레이션 이력을 맞춘다. 신규 테이블은 모든 행에 소유자를 두고 RLS가 조회·추가·수정·삭제를 소유자로 제한한다. 다른 계정의 과목이나 계획에 연결하는 삽입은 복합 외래 키가 차단한다.

## Phase 2 인수인계

- 계정 ID는 Android 토큰 교환 응답의 `user.id`와 PWA 세션의 `user.id`를 사용한다. Google 로그인 세션은 기존 학습 데이터의 로컬 저장 키와 분리했다. 기존 클라우드 동기화 호출은 화면과 자동 실행 경로에서 해제했다.
- Android의 SQLite 기록은 세션 ID와 여러 집중 구간을 갖는다. 미래 업로더는 집중 구간별 행을 만들고 동일한 `session_id`로 묶는다. 일시정지 간격은 구간 사이로 남긴다. 시작과 종료는 밀리초 정밀도의 절대 시각이다. 계획 날짜와 수동 칸의 날짜는 로컬 달력 값으로 해석한다.
- 로컬 과목 기본 ID 같은 비UUID 값은 안정적인 매핑이 필요하다. 기존 수동 기록과 집중 세션의 우선순위를 유지한 뒤에만 이전을 진행한다. 증분 읽기는 `(updated_at,id)` 커서를 사용하고, 동기화 대상 삭제는 우선 `deleted_at`을 기록한다. 실제 이전·업로드·다운로드·충돌 처리·실시간 구독은 Phase 2 범위다.

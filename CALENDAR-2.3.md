# StudyGrid 2.3 Calendar 설정과 검수

## Google Cloud 설정

1. StudyGrid의 기존 Google Cloud 프로젝트에서 **Google Calendar API**를 활성화한다. Google Auth Platform의 Branding, Audience, Data Access에서 앱 정보와 필요한 범위를 확인한다. 외부 앱의 테스트 모드에서는 실제로 사용할 계정을 테스트 사용자에 추가한다.
2. 웹 OAuth 클라이언트의 승인된 JavaScript 원본에 `https://stdgrid.vercel.app`을 등록한다. Vercel의 `NEXT_PUBLIC_GOOGLE_CLIENT_ID`는 이 웹 클라이언트 ID다. Calendar는 GIS의 브라우저용 토큰 모델을 사용한다. Calendar 전용 서버 콜백이나 클라이언트 시크릿이 필요하지 않다. 토큰은 메모리에만 두고 만료·새로고침 후 사용자가 다시 연결한다. Supabase 로그인과 별도로 승인한다.
3. Android 클라이언트의 패키지명은 `app.studygrid`다. 설치 APK의 서명 키 SHA-1을 등록한다. 기존 2.2와 같은 서명 키로 업데이트한다. 기기 전체 캘린더 읽기 권한을 요청하지 않는다.
4. 조회에는 `https://www.googleapis.com/auth/calendar.calendarlist.readonly` 및 `https://www.googleapis.com/auth/calendar.events.readonly`를 쓴다. 쓰기 작업은 사용자가 편집 권한을 요청하고 `https://www.googleapis.com/auth/calendar.events`에 동의한 뒤, 소유자 또는 작성자 역할인 캘린더에서만 허용한다. 프로덕션 외부 공개에는 Google의 범위 검토가 필요할 수 있다.
5. 앱의 연결 해제로 현재 연결을 닫을 수 있다. Google 계정의 서드 파티 연결 관리에서 기존 동의를 철회할 수 있다. 클라우드 콘솔 설정과 사용자 동의는 계정 소유자가 진행한다.

[Google 웹 토큰 모델](https://developers.google.com/identity/oauth2/web/guides/use-token-model) · [Calendar 반복 일정과 개별 발생 일정](https://developers.google.com/workspace/calendar/api/guides/recurringevents)

## 검증과 경계

- Chrome 데스크톱, 태블릿 가로·세로 및 모바일 크기에서 주요 탭, 계획 연결, 백업 다운로드·복원, Ambient를 조작했다. Browser Calendar API와 승인은 테스트 응답으로 대체해 생성·수정·삭제 요청을 확인했다. 캡처 속 ‘검수용 일정’은 테스트 자료다.
- 기존 APK를 보유한 읽기 전용 Android 에뮬레이터에 업데이트 설치했다. PWA 형식 파일의 12,345ms 구간을 별도 SQLite DB로 불러왔고 강제 INSERT 실패 뒤 원본이 유지되는지 확인했다. Android에서 내보낸 파일을 Chrome에서 전체 교체로 불러왔다. 공통 코덱에서 네 방향, 중복 병합, ID 충돌, 잘못된 버전과 참조를 검사했다.
- 실계정 승인, 실계정 반복 시리즈 편집·삭제, Spotify 실재생과 Galaxy/iPad 실기기는 미검증이다. Android 시스템 문서 선택기의 모든 제조사별 경로는 확인하지 않았다.
- 이벤트를 계획으로 연결하면 ID, 시간, 연결 시점이 저장된다. 외부 일정 전체를 백업하지 않는다. 마지막 조회물이 캐시일 때 Android가 상태를 표시하며, 캐시에 편집 식별자가 없는 항목은 편집할 수 없다. 자동 Calendar 쓰기나 Supabase 학습 데이터 양방향 동기화는 없다.

## 빌드 결과

Next.js 정적 프로덕션 빌드와 TypeScript 검사 통과. 웹 단위 테스트 15개 통과. Android assembleDebug, testDebugUnitTest 및 테스트 APK 빌드 통과. Android 단위 테스트는 12개다. 읽기 전용 에뮬레이터의 테스트 DB에서 INSERT 오류를 주입해 세션과 문서가 모두 이전 상태로 롤백됐음을 확인했다. 녹화용 장시간 타이머, 배터리 및 실계정 일정 쓰기 테스트는 수행하지 않았다.

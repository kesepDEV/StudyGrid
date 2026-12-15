# StudyGrid 2.2 연동 및 검수

웹은 넓은 화면에서 사이드바와 두 열 대시보드를 사용한다. 한 시간 안에 기록한 분량을 시간대별 막대로 표시한다. 기록 목록은 기존 웹 저장소의 연속된 5분 칸을 과목별로 묶는다. Android 기록 목록은 SQLite에 저장된 집중 구간을 선택한 날짜로 잘라 보여준다.

## Spotify 연결

1. Spotify 개발자 대시보드의 앱 설정에서 Web API 사용을 설정하고 웹 리디렉션 URI로 `https://stdgrid.vercel.app/spotify`를 정확하게 등록한다. 개발 모드는 앱에 접근 가능한 사용자로 시험한다.
2. PWA의 설정 → Spotify 연결 설정에 해당 앱의 공개 Client ID를 입력하고 연결한다. 운영자는 Vercel에 `NEXT_PUBLIC_SPOTIFY_CLIENT_ID`를 지정한 뒤 웹을 다시 빌드해 기본값을 제공할 수 있다.
3. Spotify에서 기기를 선택하고 곡을 재생한다. 설정과 Ambient에서 현재 곡을 볼 수 있다. Ambient의 Spotify 표시 스위치를 켜고 화면을 터치하면 제어 버튼이 나타난다. 권한 승인 취소, 비활성 기기, 사용 제한은 화면에서 안내한다.
4. Android는 기기의 Spotify 앱에 로그인한 뒤 [Android 앱 등록 안내](../apps/android/README.md#spotify)에 따라 패키지와 서명 지문, Android 리디렉션 URI를 등록한다. 설정 → 연동 서비스에서 공개 Client ID를 저장하고 연결한다.

웹은 Authorization Code + PKCE로 `user-read-playback-state`, `user-modify-playback-state`를 요청한다. 인증 토큰은 해당 탭의 세션 저장소에 보관한다. 설정에서 연결을 해제하면 토큰을 지운다. Web API의 재생 제어는 Premium이 필요하며 앱의 운영 모드와 기기 상태에 따라 제한될 수 있다. Android는 App Remote 구독을 통해 곡명, 표지, 아티스트와 기기가 허용한 재생 제어를 사용한다. [Spotify PKCE 가이드](https://developer.spotify.com/documentation/web-api/tutorials/code-pkce-flow) · [재생 제어 요구사항](https://developer.spotify.com/documentation/web-api/reference/start-a-users-playback)

## 검수 범위

- Chrome에서 데스크톱, 태블릿 가로·세로 및 모바일 너비로 다섯 탭과 Ambient를 조작한다. 계획 추가와 그리드 입력은 격리된 브라우저 데이터로 확인한다.
- Android 디버그 APK는 기존 앱 ID를 사용한다. 읽기 전용 테스트 에뮬레이터에서 여섯 화면을 촬영했다. Galaxy S25 실기기 및 실제 외부 계정 승인은 검수 범위에 포함되지 않았다.
- 웹은 텍스트 밝기를 제어하며 화면 유지와 전체 화면 지원 여부는 브라우저에 따른다. Android는 시스템 화면 밝기를 Ambient에서 선택적으로 낮추고 종료 시 복원한다.
- Android/PWA에서 기존 인증 경로와 로컬 기록 저장소를 사용한다. Google Calendar PWA 연동 및 양방향 학습 데이터 동기화는 후속 작업이다.

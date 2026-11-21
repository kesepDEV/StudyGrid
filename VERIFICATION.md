# 검증 기록 · 2026-11-21

환경: Windows, Node.js 24.19.0, Java 17.0.21, Android SDK 35, Gradle Wrapper 8.11.1.

| 검사 | 결과 |
| --- | --- |
| `npm test` | 5/5 통과 (모델 4개 + PostgreSQL 통합 1개) |
| `npm run typecheck` | 통과 |
| `npm run build` | Next.js 정적 배포 빌드 통과 |
| `gradlew testDebugUnitTest` | JUnit 4/4 통과 |
| `gradlew assembleDebug` | APK 생성 성공 |
| `gradlew lintDebug` | 오류 없이 통과; 의존성 업데이트 및 KTX 사용 권고 경고 있음 |
| 브라우저 기록 | 09:00 수학, 09:05 영어 입력 → 총 10분·과목별 5분 확인 |
| 브라우저 지우개 | 09:00 삭제 → 총 5분으로 감소 확인 |
| 브라우저 과목 | 과학 추가 확인 |
| 브라우저 타이머 | 시작·재로드 후 진행 복원·종료 확인 |
| 브라우저 저장 | 재로드 후 과목·입력·삭제 기록 유지 확인 |
| PWA 설치 자원 | 매니페스트와 PNG 아이콘 HTTP 200 확인 |

PostgreSQL 검사는 PGlite의 실제 PostgreSQL 엔진에서 Supabase Auth 역할과 `auth.uid()`를 모사해 실행했습니다. 다른 사용자의 데이터를 읽거나 쓸 수 없는지, 익명 사용자가 병합 함수를 실행할 수 없는지, 오래된 수정이 새 수정과 삭제를 덮어쓰지 않는지를 확인했습니다.

아직 검증하지 않은 항목: 실제 Supabase 서버에서 이메일 회원가입·로그인, Android↔웹 동기화, Android 실기기 실행, iPad Safari 설치, 완전 오프라인 재실행. 프로젝트 URL과 공개 키를 설정한 뒤 이 검증을 수행해야 합니다.

전달 APK와 웹 빌드는 Supabase 미설정 상태의 로컬 모드입니다. 테스트용 사용자 기록은 소스와 배포 파일에 포함되지 않습니다.

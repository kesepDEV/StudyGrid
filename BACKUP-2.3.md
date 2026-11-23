# StudyGrid 2.3 백업 계약

UTF-8 JSON 봉투에는 `format: "studygrid-backup"`, 정수 `schemaVersion: 1`, ISO 8601 UTC 문자열 `exportedAt`, `sourcePlatform: "android" | "web"`, 객체 `data`가 필요하다. 공통 실행 코덱은 shared/backup.js에 있다. 웹은 이 모듈을 번들링하고 Android는 동일 파일을 APK 자산으로 사용한다. Android 화면과 저장소는 Compose와 SQLite를 사용한다.

| data 필드 | 의미 |
|---|---|
| subjects | id, name, #RRGGBB color, 선택적 archived |
| plans | id, subject, title, 로컬 날짜 day, 선택적 시작 시각 startTime(HH:mm), estimate(분), actualSeconds(기존 누적분의 초 단위 값), done, progress, target, 선택적 carriedFrom |
| sessions | id, subject, 선택적 plan, spans. 각 span은 [UTC Unix 시작 밀리초, 경과 밀리초]. 종료는 두 값의 합이며 일시정지 구간은 제외한다. |
| manualRecords | 로컬 day, 0–287의 slot, subject 또는 지우개 표시 null, 수정 시점 updatedAt(Unix ms) |
| goals | 과목 ID별 일일 목표 분 |
| settings | Ambient 밝기와 위젯별 표시 설정. 기기 화면 밝기 권한, 인증, 기기별 내비게이션 설정은 이전하지 않는다. |
| calendarLinks | plan, calendar, event, 마지막 연결 시점 updatedAt, 연결 당시 start/end(Unix ms), 선택적 etag 및 state |

레거시 PWA가 시간 칸으로만 기록한 공부는 수동 칸으로 보존한다. 그 기록에서 알 수 없는 시작·종료 밀리초는 추정하지 않는다. 열린 타이머는 확정 세션에 포함되지 않는다. 2.2 이하의 로컬 저장소는 기존 키로 계속 읽는다. 기존 웹의 단순 그리드 덤프는 버전 1 백업과 다른 형식이다.

병합 시 같은 ID와 같은 내용은 재사용한다. 다른 내용이면 결정적인 접미사로 새 ID를 배정하고 과목·계획·세션 참조를 변환한다. 한 날짜·슬롯에 서로 다른 수동 기록이 있으면 현재 기기 기록이 우선한다. 일일 목표의 같은 키와 Ambient 설정도 병합 시 현재 값을 유지한다. 교체는 확인 후 전체 학습 자료를 한 번에 저장한다. Android는 복원한 소유자의 과목·계획 문서와 세션을 한 SQLite 트랜잭션에 넣는다. PWA는 한 localStorage 키에 새 문서를 커밋한다. 이전 키에 남은 값은 새 문서보다 우선하지 않는다. 파일 크기 한도는 8 MB이며 향후 호환되지 않는 변경은 별도 스키마 버전을 사용한다.

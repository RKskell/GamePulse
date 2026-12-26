# GamePulse — 프로젝트 요구사항 및 구현 계획

> 상태: 2026-12-27 기준 초기 기획. 프로젝트명 `GamePulse`는 가칭이며 변경 가능.
> 목적: **국내 Java/Spring 백엔드 개발자 취업용 첫 포트폴리오**이자, 직접 사용하려는 게임 정보 구독 서비스.

## 1. 서비스 목표

국내외 게임 관련 소식이 Steam, 게임사 공식 채널, 뉴스 매체, YouTube 등에 흩어져 있다는 문제를 해결한다.

- 신작 소식, 게임 업데이트, 게임 회사 관련 뉴스, 관심 게임의 이벤트/행사, 공식 트레일러를 한곳에서 조회한다.
- 이용자가 관심 게임을 등록하면 관련 새 소식을 우선 보여준다.
- 관심 게임에 새로운 공지가 등록되면 Discord 채널로 알림을 보낸다.
- 초기 버전에서는 실제 이용 가능한 **Steam 뉴스 수집 → DB 저장 → 웹 조회 → 관심 게임 선택 → Discord Webhook 알림** 경로를 먼저 완성한다.
- 이후 IGDB/YouTube/RSS/게임사 공식 공지/디스코드 봇 기능을 확장한다.

**포트폴리오에서 보여줄 백엔드 역량:** 외부 API 연동, 스케줄러, 정규화된 RDB 설계, 데이터 중복 방지, 트랜잭션, 예외 처리, 테스트, 비밀정보 관리, 배포/운영.

## 2. 기술 스택 (초기 기준)

| 영역 | 기술 | 비고 |
|---|---|---|
| 언어 | Java 21 LTS | 기존 PC 준비 환경 |
| 프레임워크 | Spring Boot 3.5.x | 호환성을 확인해 해당 계열의 안정 버전 사용. 무단 대규모 업그레이드 금지 |
| 서버 | Spring MVC, Spring Web | REST API + 서버 렌더링 페이지 |
| DB | MySQL 8.4 | PostgreSQL 아님. Windows에 별도 설치한 MySQL을 기본 사용 |
| ORM | Spring Data JPA / Hibernate | |
| DB 마이그레이션 | Flyway | 스키마 이력 관리, 초기부터 도입 권장 |
| 화면 | Thymeleaf + HTML/CSS/JavaScript | 초기에는 React를 넣지 않음 |
| 빌드 | Gradle Wrapper | 별도 글로벌 Gradle 설치를 요구하지 않음 |
| 검증 | Bean Validation | |
| 테스트 | JUnit 5, Mockito, Spring Boot Test | |
| API 검증 | Postman | |
| 버전 관리 | Git/GitHub | |
| 컨테이너 | Docker Desktop, Docker Compose | 필요 시 로컬 실행 재현 및 배포 |
| 스케줄링 | Spring `@Scheduled` | 초기에는 단일 인스턴스 기준 |
| 알림 | Discord Webhook | 이후 Java 기반 Discord Bot(JDA) 검토 |
| 인증/인가 | Spring Security | 다중 사용자 단계에서 적용. 최초 수집 파이프라인 개발을 방해하지 않도록 단계적으로 |

**개발 PC 상태:** Windows, VS Code 및 Java/Spring 확장팩, JDK 21, Git, MySQL Server 8.4, MySQL Workbench, Postman, Docker Desktop을 준비하는 흐름까지 논의했음. 각각 **실제 설치 및 실행 성공 여부는 Codex가 확인해야 함**. Codex는 사용자의 로컬 PC에 접근 가능한 환경에서만 명령을 실행할 것.

## 3. MVP 범위 (반드시 구현)

1. **게임 관리:** Steam App ID가 있는 대상 게임을 5~10개 등록/조회할 수 있다. 초기에는 시드 데이터 또는 개발용 관리 기능으로 충분하다.
2. **뉴스 수집:** Steam 공식 Web API의 게임 공지를 조회하고 DB에 저장한다. API의 실제 지원 범위·파라미터·사용 조건을 구현 시 공식 문서로 확인한다.
3. **뉴스 조회 웹 UI:** 최신 뉴스 목록, 제목 검색, 게임별 필터, 게임 상세 페이지에서 해당 게임의 소식 조회.
4. **관심 게임 관리:** 사용자가 게임을 관심 목록에 추가/삭제할 수 있다. MVP 초기 개발은 단일 로컬 사용자 모드로 시작해도 되지만, 다중 사용자 공개 서비스 이전에는 인증/인가와 사용자별 데이터 분리를 구현한다.
5. **디스코드 알림:** 새로 수집된 관심 게임의 공지를 Discord Webhook으로 지정된 테스트 채널에 발송한다.
6. **중복 방지:** 동일 공지를 반복 수집해도 DB 중복 행과 중복 Discord 메시지가 발생하지 않아야 한다.
7. **안정성:** 타임아웃·재시도 제한·유효성 검사·로그·기본 테스트가 있어야 한다.
8. **실행 가능성:** 환경변수/설정 예시, DB 마이그레이션, 실행 가이드, 테스트 명령을 제공한다.

### MVP에서 제외할 것 (확장 단계)

- 모든 게임사/뉴스 매체의 자동 크롤링, 전체 업계 뉴스 완전 커버리지
- IGDB를 이용한 게임 메타데이터 자동 보강
- YouTube 트레일러 API 연동
- 게임 행사 캘린더 및 행사 자동 수집
- 게임 회사 팔로우/개인화 추천/AI 요약
- 슬래시 커맨드가 있는 Discord 봇(JDA), 디스코드 계정 OAuth2 연동
- Redis/Kafka/MSA/React 등 초기 목표와 무관한 복잡성

## 4. 기본 사용자 화면

- `/` 최신 게임 뉴스 피드: 제목, 게임, 출처, 게시일, 원문 링크. 검색/게임 필터.
- `/games` 관심 대상 게임 목록, 이름 검색.
- `/games/{id}` 게임 상세, 연관 뉴스 목록, 관심 등록/해제.
- `/favorites` 관심 게임과 관심 게임의 소식 목록.
- 향후 `/settings/notifications`: Discord 채널 연결, 알림 선호도.

UI는 기능 중심의 반응형 기본 디자인으로 개발. 웹에서 뉴스 기사 본문 전체를 무단 재게시하지 않는다. 제공처가 허용하는 제목/요약/메타데이터와 **원문 링크** 중심으로 구성한다.

## 5. 데이터 모델 — 초안

실제 코딩 전 ERD를 작성하고, 컬럼·제약조건은 구현하며 조정한다.

- `games`: `id`(PK), `name`, `steam_app_id`(UNIQUE, nullable for future providers), `created_at`, `updated_at`.
- `news_items`: `id`(PK), `game_id`(FK), `source`(e.g. STEAM), `external_id`, `title`, `summary`(nullable), `source_url`, `published_at`(UTC), `collected_at`(UTC). UNIQUE(`source`, `external_id`)가 적절한지 API에서 ID 범위를 확인한 뒤 결정; 필요하면 `game_id`/`source_url`을 식별키에 포함.
- `favorite_games`: 초기 단일 사용자 모드에서는 `id`, `game_id`(UNIQUE); 사용자 기능 추가 시 `user_id`, `game_id`의 복합 UNIQUE로 전환.
- `notification_deliveries`: `id`, `news_item_id`(FK), `destination_key`(Webhook/채널 식별용 내부 키, 비밀 URL 저장 금지), `status`(PENDING/SENT/FAILED), `attempt_count`, `sent_at`, `last_error`(민감 정보 제거). UNIQUE(`news_item_id`, `destination_key`).
- `users`: 다중 사용자 단계에 도입. 비밀번호를 평문 저장하지 않으며 Spring Security 사용.

초기 예시는 설계 초안이다. 알림 대상 모델이나 게임 뉴스의 관계는 실제 수집 데이터에 맞추어 문서에 이유를 남긴다.

## 6. 수집·발송 비즈니스 규칙

1. **Steam 수집기:** 대상 앱 목록을 순회하며 새 뉴스를 가져온다. API 키 필요 여부와 Rate Limit은 공식 문서를 통해 확인하고 이에 맞게 구성한다.
2. **주기:** 개발용 기본 30~60분마다 동기화. 프로퍼티로 변경 가능. 테스트를 위해 수집 로직은 스케줄러와 분리해 서비스 단위로 실행 가능해야 한다.
3. **멱등성:** 동일 외부 뉴스 ID는 DB에 한 번만 저장. 중복 삽입 경쟁까지 고려해 UNIQUE 제약과 예외 처리를 설계한다.
4. **게시일:** 외부 원본 시각과 수집 시각을 구별해 저장. DB 기준 UTC, UI 표시는 한국 시간(Asia/Seoul)으로 변환 가능.
5. **초기 수집:** 과거 뉴스 전체에 대한 Discord 알림 폭탄을 피한다. 초기 데이터 적재 시 알림 제외 또는 최신 항목만 알림 등 정책을 명시하고 테스트한다.
6. **알림:** 새로 확보한 관심 게임의 뉴스에 대해, 채널별 전송 이력을 통해 재수집이나 재시작 이후에도 중복 알림을 막는다. Discord 실패 시 실패로 기록하며 제한적인 재시도 전략을 사용한다.
7. **장애 대응:** 외부 API 장애가 발생해도 기존 뉴스 조회가 계속 가능해야 한다. 적절한 타임아웃, 오류 로그, 실패 격리.
8. **보안:** Discord Webhook URL, DB 비밀번호, API 키는 `.env`/환경변수로만 주입하고 Git에 커밋하지 않는다. `.env.example`에는 예시 키 이름만 둔다.
9. **이용 조건:** Steam, IGDB, YouTube, RSS 등 각 공급자의 API/콘텐츠 이용 약관을 존중한다. 무단 스크래핑이나 기사 전문 재배포를 초기 구현에 넣지 않는다.

## 7. REST API 제안 (가변)

| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/api/games` | 게임 목록/검색 |
| GET | `/api/games/{id}` | 게임 상세 |
| GET | `/api/news` | 최신 뉴스, `gameId`, `q`, 페이지 조건 |
| GET | `/api/games/{id}/news` | 게임별 뉴스 |
| GET | `/api/favorites` | 관심 게임 목록 |
| POST | `/api/favorites/{gameId}` | 관심 게임 추가 |
| DELETE | `/api/favorites/{gameId}` | 관심 게임 삭제 |

수집 강제 실행 API는 공개 API로 노출하지 않는다. 필요 시 **로컬 개발 프로필에서만** 활성화하거나 CLI/테스트에서 호출한다. 요청 검증, 일관된 오류 형식, 페이징과 정렬을 적용한다.

## 8. 개발 순서 및 각 단계 완료 기준

### Phase 0 — 프로젝트 기초
- Java 21, Git, MySQL 연결 가능 여부를 확인한다. 설치가 확인되지 않으면 추측하지 말고 실행 방법을 안내한다.
- Gradle Wrapper 포함 Spring Boot 프로젝트를 생성한다. 핵심 의존성: Web, Data JPA, Thymeleaf, Validation, MySQL Driver, Test, Flyway.
- `application.yml`의 민감정보를 환경변수로 받는다. `.gitignore`, `.env.example`, 기본 README, Docker Compose(선택)를 구성한다.
- `/` 또는 `/health`가 정상 응답하고 DB 연결이 확인되면 완료.

### Phase 1 — 게임/Steam 뉴스 데이터 파이프라인
- `games`, `news_items` DB 마이그레이션과 엔티티·리포지토리·서비스를 구현한다.
- 1~2개 테스트 게임으로 Steam 뉴스 수집을 검증하고, 이후 5~10개까지 설정/시드로 늘린다.
- 외부 뉴스 ID 기반 중복 방지, 요청 타임아웃, 오류 처리, 모의 응답 기반 테스트를 작성한다.
- `GET /api/games`, `GET /api/news`와 최소 HTML 피드를 만든다.
- 뉴스 재수집 시 행이 증가하지 않는 자동 테스트가 있어야 완료.

### Phase 2 — 웹 탐색과 관심 게임
- 검색, 게임별 필터, 상세 페이지, 관심 추가/삭제 및 관심 뉴스 화면을 구현한다.
- 초기에는 로컬 단일 사용자로 처리 가능하지만, 공개 서비스에서는 실사용자 인증/인가 없이 단일 관심 목록을 공유하지 않는다.
- 데이터 유효성, 페이지네이션, 오류 페이지, 테스트를 구현한다.

### Phase 3 — Discord Webhook 알림
- 테스트 채널 Webhook을 환경변수로 연결한다.
- 관심 게임의 **새 뉴스**만 대상으로 전송 큐/전송 이력(간단한 DB 테이블)을 구현한다.
- 재수집·프로세스 재시작 시 중복 알림 방지, 실패 기록, 제한적 재시도, 과거 뉴스 초도 적재 알림 방지를 검증한다.

### Phase 4 — 배포와 품질
- Dockerfile 및 Compose 또는 명확한 로컬 실행 가이드 정리.
- JUnit/통합 테스트 보완, 로그, 오류 처리, README, ERD, 아키텍처 다이어그램, API 문서를 작성한다.
- `./gradlew test`, `./gradlew bootRun`이 재현 가능해야 한다. 공개 배포 시 보안·비밀정보·사용자 인증 재검토.

### Phase 5 — 추가 확장 (MVP 완료 후 별도 결정)
- IGDB 게임 메타데이터, YouTube 공식 트레일러, 공식 RSS/게임사 공지, 이벤트 캘린더.
- 게임 회사 구독, 알림 분류 설정, Discord Bot(JDA) 슬래시 명령어.
- 로그인/멀티 유저 및 사용자별 Discord 구독 정책 고도화.

## 9. 테스트와 납품 기준

- 외부 API를 직접 호출하지 않는 단위 테스트: 파싱, 중복 뉴스, 오류 응답, 관심 목록, 알림 대상 필터.
- DB 실제 연결 기반 통합 테스트: UNIQUE 제약, CRUD, 재수집 멱등성. MySQL 특성이 중요할 경우 테스트 컨테이너 사용 여부를 평가.
- API 사용/실행 설명이 README에 있음: 필수 환경변수, DB 생성, 실행 명령, 주요 엔드포인트, 테스트 명령.
- 디스코드 Webhook 비밀 URL 및 DB 자격증명이 커밋되지 않음.
- 네트워크·API 자격증명이 없는 경우 애플리케이션의 기본 실행 및 테스트가 가능한 구조를 지향하고, 필요한 테스트는 모의 응답으로 대체.
- 확인하지 않은 설치 상태, API 응답, 테스트 통과 여부를 성공한 것처럼 보고하지 않는다.

## 10. Codex에 기대하는 작업 방식

- **첫 실행에서는 Phase 0과 Phase 1의 최소 동작 경로부터 시작한다.** 전체 고급 기능을 한 번에 만들지 않는다.
- 작업 전 기존 저장소가 있는지 확인하고, 있다면 코드를 보존하면서 현재 상태를 요약한다. 기존 파일/커밋을 독단적으로 삭제하지 않는다.
- 애매한 선택은 위의 MVP/단순성 우선 원칙에 따라 합리적으로 결정하고 이유를 문서에 기록한다.
- 구현 후 실행 명령, 테스트 결과, 실제 확인한 동작, 미완성 항목, 다음 단계 우선순위를 구체적으로 보고한다.
- 사용자의 GitHub 저장소 생성·푸시, 실제 Discord Webhook 발급, API 키 발급처럼 외부 권한이 필요한 작업은 임의로 수행하지 않는다. 필요한 조치와 변수 이름만 안내한다.

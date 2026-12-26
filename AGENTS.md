# Codex 작업 지침 — GamePulse

이 저장소는 Java 21 + Spring Boot + MySQL 기반 **게임 정보 수집·구독·Discord 알림 웹 플랫폼**이다. 상세 요구사항과 단계별 완료 기준은 반드시 [`PROJECT_SPEC.md`](./PROJECT_SPEC.md)를 읽고 따른다.

## 우선순위
1. 외부 API와 DB를 연결한 작고 검증 가능한 End-to-End 구현.
2. Steam 공지 수집 → DB 저장(중복 방지) → 웹/API 조회.
3. 관심 게임 관리 → Discord Webhook 알림.
4. 품질·배포·문서화. IGDB/YouTube/JDA는 MVP 이후.

## 기술/구조 규칙
- Java 21, Spring Boot 3.5.x, Gradle Wrapper, MySQL 8.4, Spring Data JPA, Flyway, Thymeleaf, JUnit/Mockito.
- `controller / service / repository / domain / dto / external / config` 등 역할 분리를 유지하며 컨트롤러에 수집·DB 비즈니스 로직을 몰지 않는다.
- 외부 Steam API는 별도 클라이언트로 추상화하여 모킹 가능하게 만든다.
- `@Scheduled`는 수집 서비스 호출 역할만 맡긴다. 타임아웃·오류 대응·중복 방지 구현.
- API 키, MySQL 비밀번호, Discord Webhook URL을 소스에 하드코딩하거나 Git에 커밋하지 않는다. `.env.example` 제공.
- 다른 게임 뉴스 사이트의 기사 전체를 무단 복제하지 않는다. 공식 API/허용된 메타데이터/원문 링크 중심.
- 데이터베이스 변경은 Flyway 마이그레이션으로 관리한다.
- 프로젝트는 처음부터 마이크로서비스/Redis/Kafka/React를 도입하지 않는다.

## 작업 순서
1. 시작할 때 파일 트리, 기존 구현, 빌드·환경 구성부터 확인.
2. 첫 번째 작업은 `PROJECT_SPEC.md`의 Phase 0~Phase 1 **최소 구현**. API 인증 정보가 없어도 구조와 모의 테스트가 동작하도록 만들 것.
3. 구현할 때마다 관련 테스트 추가 후 가능한 범위에서 실제 실행.
4. 마무리 보고에는 `변경 파일 / 실행법 / 테스트 결과 / 남은 작업 / 사용자에게 필요한 설정` 포함.

## 명시적 제약
- 사용자가 지시하지 않은 저장소 삭제·강제 초기화·파괴적 DB 조작을 하지 않는다.
- API 호출/인터넷/설치가 불가능한 환경이면 실패를 숨기지 말고, 실행 가능한 코드와 검증되지 않은 항목을 구분하여 보고한다.
- 다중 사용자 배포 전에는 계정별 관심 게임과 비밀 설정의 분리, 인증·인가를 반드시 구현한다.

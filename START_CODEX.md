# Codex 시작 프롬프트

이 저장소의 `AGENTS.md`와 `PROJECT_SPEC.md`를 먼저 읽고 작업해줘.

GamePulse는 Java 21 / Spring Boot 3.5.x / Gradle / MySQL 8.4 / Thymeleaf로 만드는 게임 정보 수집·관심 게임 구독·Discord 알림 플랫폼이고, 목표는 백엔드 취업용 포트폴리오야.

**지금은 Phase 0~Phase 1의 최소 동작 경로를 실제 구현해줘.**

1. 저장소와 개발 환경 상태를 먼저 확인하고, 기존 파일은 보존해줘.
2. Spring Boot 기본 구조·환경설정·Flyway 마이그레이션을 생성해줘.
3. 게임(steamAppId)과 Steam 뉴스 엔티티/서비스/리포지토리를 구현해줘.
4. 공식 Steam 뉴스 API 클라이언트를 분리하고, 수집 시 동일 뉴스를 중복 저장하지 않도록 처리해줘.
5. `GET /api/games`, `GET /api/news`와 기본 HTML 뉴스 피드를 구현해줘.
6. 수집 및 중복 방지 테스트를 추가하고, 가능한 범위에서 실행해줘.
7. `.env.example`과 README에 MySQL 연결, 실행/테스트 명령, 외부 API 설정을 기록해줘.

첫 작업에서 IGDB, YouTube, Discord Bot, 복잡한 인증/UI는 구현하지 말고 후속 단계로 남겨줘. 실제 API 호출이 불가능하면 모의 응답 테스트로 검증하고 그 사실을 보고해줘. 마지막에는 변경된 파일, 실행 방법, 테스트 결과, 남은 작업을 구체적으로 정리해줘.

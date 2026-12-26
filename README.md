# GamePulse

Steam 게임 공지를 주기적으로 수집해 MySQL에 저장하고 최신순으로 보여 주는 로컬 웹 앱입니다. 게임별로 공지를 검색하고 관심 게임의 소식만 모아 볼 수 있습니다. 현재 범위는 [구현 계획](PROJECT_SPEC.md)의 Phase 0~2입니다.

- Java 21, [Spring Boot 3.5.16](https://docs.spring.io/spring-boot/3.5/system-requirements.html), Gradle Wrapper 8.14.4, MySQL 8.4
- Spring MVC, Spring Data JPA, Flyway, Thymeleaf, Bean Validation
- 초기 게임은 Counter-Strike 2, Dota 2, PUBG: BATTLEGROUNDS, Stardew Valley, Terraria입니다.

## 1. 테스트부터 실행하기

프로젝트 루트에서 PowerShell로 실행합니다. JDK 21이 필요하며 최초 실행에는 Gradle과 의존성을 내려받을 인터넷 연결이 필요합니다.

```powershell
java -version
.\gradlew.bat test
```

테스트는 Steam 모의 응답과 메모리 H2(MySQL 호환 모드)를 사용합니다. 로컬 MySQL, Steam 키, `.env` 없이 실행됩니다. 수집·중복 방지, 검색과 페이징, 관심 게임 등록·해제, 다른 출처의 브라우저 요청 차단, API 오류와 HTML을 확인합니다. 결과는 `build/reports/tests/test/index.html`에서 볼 수 있습니다. 의존성이 캐시에 있으면 `.\gradlew.bat test --offline --rerun-tasks`로 다시 검증할 수 있습니다.

## 2. 로컬 MySQL 준비

이미 이 PC에서 전용 인스턴스를 설정했고 `.local\start.bat`와 `.env`가 있다면 프로젝트 루트에서 `.\.local\start.bat`를 실행하고 4절로 이동하세요. 종료는 `.\.local\stop.bat`입니다. 이 구성은 `127.0.0.1:3307`의 별도 MySQL과 `.local/data`를 사용합니다. `.local`과 `.env`에는 로컬 접속 정보가 있으므로 공유하거나 커밋하지 마세요. 새로 복제한 환경에서는 아래 방법으로 설정합니다.

Windows 기본 설치 예시입니다. 서비스 이름과 경로가 다르면 설치 환경에 맞게 조정하세요. 서비스 시작에는 관리자 권한이 필요할 수 있습니다.

```powershell
Get-Service MySQL84
Start-Service MySQL84
& 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe' -u root -p
```

처음 설정할 때만 MySQL Workbench 또는 위 콘솔에서 전용 DB와 계정을 만듭니다. 같은 이름이 이미 사용 중이면 새 이름을 정하고 연결 설정도 변경하세요.

```sql
CREATE DATABASE gamepulse CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'gamepulse'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
    ON gamepulse.* TO 'gamepulse'@'127.0.0.1';
```

`CREATE USER` 결과에 표시되는 생성 비밀번호를 안전하게 보관하세요. 애플리케이션이 시작할 때 Flyway가 테이블과 초기 데이터를 생성하고 Hibernate가 매핑을 검증합니다. [ERD와 중복 키 설계](docs/ERD.md)를 참고하세요.

## 3. 설정 및 실행

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

`.env`의 `DB_PASSWORD=` 뒤에 위에서 생성한 비밀번호를 입력합니다. Spring이 프로젝트 루트의 파일을 Java properties 형식으로 읽습니다. 따옴표는 쓰지 않고 역슬래시는 두 번 입력합니다. OS 환경변수로도 지정할 수 있으며 환경변수가 우선합니다. `.env`는 Git에서 제외됩니다.

| 변수 | 기본값 또는 용도 |
| --- | --- |
| `DB_PASSWORD` | 필수. 전용 MySQL 계정 비밀번호 |
| `DB_USERNAME` | `gamepulse` |
| `DB_URL` | `jdbc:mysql://127.0.0.1:3306/gamepulse?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true` |
| `STEAM_COLLECTION_ENABLED` | `true`. 외부 호출 없이 저장된 뉴스만 보려면 `false` |
| `STEAM_COLLECTION_INTERVAL` | `1h`. 이전 수집 종료 후 대기 시간. 예시 `30m` |

```powershell
.\gradlew.bat bootRun
```

[로컬 피드](http://127.0.0.1:8080/)에 접속합니다. 기본 설정에서는 시작 직후 백그라운드에서 첫 수집을 수행합니다. 빈 화면이면 콘솔에서 게임별 `Processed` 로그를 확인한 뒤 새로고침하세요. 종료는 Ctrl+C입니다. macOS 또는 Linux에서는 `./gradlew test`, `./gradlew bootRun`을 사용합니다. 실행 권한이 없다면 먼저 `chmod +x gradlew`를 실행하세요.

## 4. 웹 화면과 API

[최신 공지](http://127.0.0.1:8080/)에서 게임과 제목을 조합해 검색할 수 있습니다. 게임 이름을 누르면 상세 화면이 열리고 공지 제목을 누르면 원문이 새 탭에 열립니다. [게임 목록](http://127.0.0.1:8080/games) 또는 상세 화면에서 별 버튼으로 관심 게임을 등록하면 [관심 게임](http://127.0.0.1:8080/favorites)에 해당 게임의 공지만 모입니다. 관심을 해제해도 수집된 공지는 유지됩니다.

| 메서드와 경로 | 응답 |
| --- | --- |
| `GET /`, `GET /games/{id}`, `GET /favorites` | HTML 공지 목록. 제목 검색, 페이지당 20개, 한국 시간 |
| `GET /games` | 게임 이름 검색 및 관심 등록·해제 |
| `GET /api/games?q=dota` | 이름이 일치하는 게임 배열 |
| `GET /api/games/{id}` | 게임 ID, 이름, Steam App ID |
| `GET /api/news?gameId=1&q=update&page=0&size=20` | 선택한 게임의 제목 검색. `favoritesOnly=true`로 관심 게임만 조회 가능 |
| `GET /api/games/{id}/news` | 게임별 공지 배열. `q`, `page`, `size` 지원 |
| `GET /api/favorites` | 관심 게임 배열 |
| `POST /api/favorites/{gameId}` | 관심 등록. 이미 등록해도 204 |
| `DELETE /api/favorites/{gameId}` | 관심 해제. 이미 해제해도 204 |

경로 및 필터의 ID는 `/api/games`에서 받은 내부 `id`입니다. `q`는 앞뒤 공백을 제외해 대소문자 구분 없이 부분 일치로 검색하며 입력은 최대 100자입니다. 필터는 생략할 수 있습니다. 뉴스 API는 UTC 게시 시각과 내부 ID의 내림차순이며 `page`는 0부터, `size`는 1~100(기본 20)입니다. 범위를 벗어나면 400, 등록되지 않은 게임은 404와 함께 `status`, `message`를 반환합니다.

```powershell
Invoke-RestMethod http://127.0.0.1:8080/api/games
Invoke-RestMethod 'http://127.0.0.1:8080/api/news?page=0&size=5'
```

앱을 재시작하거나 다음 수집을 기다린 뒤 MySQL에서 아래 쿼리를 실행하세요. 같은 응답을 반복 수집하면 행 수가 유지되며, 중복된 키를 찾는 두 번째 쿼리의 결과는 0행입니다.

```sql
SELECT game_id, COUNT(*) AS total FROM gamepulse.news_items GROUP BY game_id;
SELECT game_id, source, external_id, COUNT(*) AS copies
FROM gamepulse.news_items
GROUP BY game_id, source, external_id HAVING COUNT(*) > 1;
```

## 수집 정책과 한계

- [Steam ISteamNews/GetNewsForApp v2](https://partner.steamgames.com/doc/webapi/ISteamNews)의 공개 메서드를 키 없이 호출합니다. 앱별로 `feeds=steam_community_announcements`, `count=20`, `maxlength=1`, `format=json`을 사용하며 본문을 저장하거나 재게시하지 않습니다.
- [Steam Web API 이용 조건](https://steamcommunity.com/dev/apiterms)의 일일 한도는 100,000회입니다. 게임 5개를 매시간 수집하면 재시작을 제외하고 하루 약 120회 호출합니다. 공개 배포 전에는 이용 조건과 고지 의무를 다시 확인하세요.
- 연결 제한은 3초, 읽기 제한은 8초입니다. 실패한 게임은 다음 주기에 재시도합니다. 네트워크 요청 중에는 DB 트랜잭션을 열어 두지 않습니다. 기존 데이터 조회는 계속 가능합니다.
- 동일한 게임·출처·외부 ID의 공지는 DB의 UNIQUE 제약과 MySQL의 `ON DUPLICATE KEY UPDATE`로 최초 행을 유지합니다. 수정된 공지 동기화와 과거 전체 수집은 지원하지 않습니다. 수집 사이에 한 게임의 공지가 20개를 넘으면 일부가 누락될 수 있습니다.
- 서버는 기본적으로 `127.0.0.1`에만 바인딩합니다. 강제 수집 API는 없습니다. 현재 한 DB에 관심 목록 한 개를 보관하며, 이 PC의 다른 프로세스도 접근할 수 있습니다. 외부에 공개하지 마세요. 다중 사용자 배포 전에는 인증·인가와 계정별 관심 목록 및 비밀 설정 분리가 필요합니다. Discord 알림은 Phase 3에서 추가합니다.

# GamePulse 아키텍처

한 대의 PC에서 Spring Boot 프로세스 하나와 MySQL 한 개를 실행한다. 웹 요청은 저장된 데이터를 읽으므로 Steam 응답을 기다리지 않는다.

```mermaid
flowchart LR
    B["브라우저 / REST 클라이언트"] --> W["Spring MVC · Thymeleaf / JSON"]
    W --> Q["FeedService · FavoriteService"]
    Q --> DB[("MySQL 8.4")]
    W --> H["읽기 전용 상태 집계"]
    H --> DB
    S["SteamScheduler"] --> C["NewsCollectionService"]
    C --> SC["SteamCollectionService"] --> A["SteamWebApiClient"] --> Steam["Steam Web API"]
    SC --> N
    C --> N["NewsBatchService"]
    I["AppStoreScheduler"] --> C
    C --> AS["AppStoreClient"] --> Apple["Apple Lookup · KR"]
    ES["EndfieldScheduler"] --> EC["EndfieldNoticeService"]
    EC --> EF["로컬 RSS·Atom / Google 알리미 피드"]
    EC --> N
    W --> T["TrailerService"]
    W --> ECAL["EventCalendarService"] --> ER["EventRepository"] --> DB
    W --> ED["EventEditor"] --> ER
    T --> DB
    Y["TrailerScheduler"] --> T
    T --> YT["YouTube Data API · 선택"]
    B -->|"재생 선택"| Player["YouTube 내장 플레이어"]
    N -->|"공지와 발송 예약 함께 저장"| DB
    D["DiscordScheduler"] --> F["DeliveryService"]
    F -->|"선점 후 결과 기록"| DB
    F --> P["DiscordWebhookClient"] --> Discord["Discord"]
```

## 요청과 데이터 흐름

1. **조회** — 컨트롤러에서 검색어·ID·페이지를 검증한다. Spring Data JPA가 필요한 열만 읽고 내부 ID로 공지 순서의 동률을 해소한다. 화면에서는 한국 시간으로, [REST API](API.md)에서는 UTC로 표시한다.
2. **수집** — 기본 1시간 간격으로 Steam 게임을 순회한다. HTTP 연결과 응답에는 각각 3초, 8초 제한을 둔다. 실패한 게임은 다음 주기에 재시도한다. 로그의 `STEAM collection finished`에서 처리에 성공한 게임 수, 실패 수와 새 공지 수를 확인할 수 있다.
3. **저장** — HTTP 호출이 끝나면 [NewsBatchService](../src/main/java/dev/gamepulse/service/NewsBatchService.java)가 게임 행을 잠근다. 첫 정상 수집 뒤에 발견한 신규 공지 중 관심 등록과 발송 설정을 모두 만족하는 건만 같은 트랜잭션에서 예약한다. 관심 변경도 같은 게임 행을 잠근다. [제약조건과 인덱스](ERD.md)는 동시 처리 시 중복을 막는다.
4. **발송** — 수집과 발송 작업이 별도 스레드에서 실행될 수 있도록 스케줄러 풀 크기를 5로 둔다. 발송기는 직전 작업이 끝나고 5초 뒤 한 건을 확인한다. 선점 트랜잭션을 커밋한 뒤 Discord를 호출하고 결과를 기록한다. 알림 분류 설정은 새 예약을 만들 때 적용한다.

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> CANCELLED: 관심 해제
    PENDING --> SENDING: 선점 성공
    SENDING --> SENT: 성공 응답
    SENDING --> FAILED: 오류 응답이나 연결 실패
    FAILED --> SENDING: 재시도 시각 도달
    FAILED --> CANCELLED: 재시도 전 관심 해제
    SENDING --> UNKNOWN: 결과 불명 또는 중단
```

최대 3회 시도하며 재시도 기본 대기는 30초와 120초다. 429 응답의 제한 시간이 더 길면 그 시간을 따른다. 발송 후 응답을 받지 못했거나 다음 선점 시 2분 이상 지난 발송 건은 `UNKNOWN`으로 두고 자동 재발송하지 않는다. 외부 서버의 처리와 DB 커밋 사이에 장애가 나면 전달 여부를 확정할 수 없다. 이미 선점한 발송은 관심 해제로 취소되지 않을 수 있다.

## 게임별 알림 분류와 결과

- [설정 화면](../src/main/resources/templates/notifications.html)은 관심 등록과 독립적으로 게임별 분류를 저장한다. `POST /settings/notifications/{gameId}`에서 `SAVE`는 선택한 분류를 저장하고 `RESET`은 기본값으로 복원한다. 설정 변경은 해당 게임 행을 잠그고 수행한다. 외부 출처의 브라우저 쓰기 요청을 차단한다.
- [NotificationPreferences](../src/main/java/dev/gamepulse/service/NotificationPreferences.java)는 게임별 선택이 없으면 `DISCORD_CATEGORIES`를 쓴다. 직접 저장한 선택이 환경변수의 기본값을 대체한다. 선택을 모두 해제해 저장하면 이 게임의 신규 예약이 중지된다. 관심 해제 시에도 분류 설정은 남는다.
- [NewsBatchService](../src/main/java/dev/gamepulse/service/NewsBatchService.java)는 첫 수집 여부와 Discord 대상, 관심 등록을 검사한 후 게임별 규칙을 한 번 읽는다. 선택한 주제가 여러 개 일치해도 공지 하나를 한 번만 예약한다. 분류 변경은 기존 대기 건과 과거 공지에 영향을 주지 않는다.
- 관심 해제 시 [발송 저장소](../src/main/java/dev/gamepulse/repository/DeliveryRepository.java)는 대기 건을 취소하고, 전송 중인 건에는 재시도 취소를 표시한다. 이후 재등록하더라도 해당 요청의 재시도는 만들지 않는다. 성공·결과 불명 등 응답 자체와 대상별 요청 제한 시간은 유지한다.
- [대기열 진단](../src/main/java/dev/gamepulse/service/DeliveryQueueService.java)은 한 번 읽은 시각과 현재 발송 대상을 기준으로 읽기 전용 트랜잭션에서 집계와 목록을 조회한다. SQL에서 대상 키를 비교하고 화면에는 구분값만 전달한다. 발송이 꺼지면 현재 대상을 추정하지 않는다. 요청 제한은 취소된 알림에도 남을 수 있어 전체 이력에서 현재 대상의 유효한 제한을 찾는다.
- 미리보기는 최근 최대 20건에 선택한 분류를 적용한다. 실제 발송이나 예약은 실행하지 않는다. [발송 결과](API.md)는 재시도 예정 시각이 남은 실패를 `RETRY`로 표시하며 원래 DB 상태와 발송 로직을 바꾸지 않는다.
- 발송 이력을 읽을 때 [DeliveryIssue](../src/main/java/dev/gamepulse/dto/DeliveryIssue.java)가 표시 상태와 마지막 오류 코드를 정해진 한국어 문구로 변환한다. 화면과 REST API는 같은 결과를 사용한다. 원본 오류는 응답 객체에 담지 않으며, 재시도 중이거나 취소된 행에 남은 이전 오류도 표시하지 않는다.

## 공지 수정 반영

[NewsBatchService](../src/main/java/dev/gamepulse/service/NewsBatchService.java)는 게임 행을 잠근 뒤 수집한 ID에 해당하는 기존 공지를 한 번에 읽는다. 한 묶음 안에 같은 ID가 반복되면 첫 항목을 사용한다. 새 행만 발송 예약을 검토한다.

- [NewsItem](../src/main/java/dev/gamepulse/domain/NewsItem.java)은 기존 제목과 URL을 대소문자까지 비교하고 엔드필드 주제는 순서와 무관하게 비교한다. 변경이 있으면 JPA가 관리하는 객체에 반영하고 트랜잭션 안에서 갱신한다. 게시 시각만 달라진 경우에는 수정으로 세지 않는다.
- 검색 피드에서 한 번 확인한 엔드필드 ID는 이후 같은 ID의 로컬 복사본으로 덮어쓰지 않는다. App Store는 최신 버전과 같은 ID 및 출시 시각의 정정을 반영하고 이전 버전 응답은 건너뛴다.
- 수정으로 발송 자격을 다시 판정하지 않는다. 기존 대기 건은 발송기가 선점할 때의 제목과 링크를 사용한다. 이미 선점한 건이나 전송을 마친 메시지는 소급 변경하지 않는다.
- 수집 범위 안에 다시 등장한 공지만 비교한다. 본문만 바뀐 경우나 공급자가 삭제한 글은 감지할 수 없다.
- Steam과 엔드필드의 원문 상태는 사용자가 [피드](../src/main/resources/templates/feed.html)에서 직접 확인해 남긴다. 검색 결과에서 빠지거나 일시적으로 연결에 실패한 경우에도 삭제로 판단하지 않는다. 서버는 상태 확인용 외부 요청을 보내지 않는다.
- [NewsSearch](../src/main/java/dev/gamepulse/dto/NewsSearch.java)는 웹과 REST API의 공통 검색 조건이다. [한국 시간 변환](../src/main/java/dev/gamepulse/domain/KoreanTime.java)으로 선택한 날짜의 다음 날 자정을 구한 뒤 DB에서 그 시각보다 이른 확인 기록만 고른다. 필터와 정렬을 적용한 뒤 페이지를 자른다. 미확인은 조회 조건으로만 쓰며 기록할 수 없는 App Store 항목은 제외한다.
- [저장소](../src/main/java/dev/gamepulse/repository/NewsRepository.java)는 공지 ID, 출처, 수정 횟수를 조건으로 확인 결과와 시각만 갱신한다. 수집 중 기존 공지 행을 잠가 주소 변경과 수동 기록이 엇갈리지 않게 한다. [공지](../src/main/java/dev/gamepulse/domain/NewsItem.java)의 URL이 바뀌면 이전 주소의 결과를 초기화한다. 발송 예약과 이력에는 영향을 주지 않는다.

## 이벤트 캘린더

[화면과 API](../src/main/java/dev/gamepulse/controller/EventController.java)는 [같은 서비스](../src/main/java/dev/gamepulse/service/EventCalendarService.java)를 사용한다. 요청마다 Clock에서 현재 시각을 한 번 읽는다. [저장소](../src/main/java/dev/gamepulse/repository/EventRepository.java)는 한국 시간의 월 시작과 다음 달 시작을 UTC로 바꿔 그 구간과 겹치는 일정을 찾는다. 월을 넘어가는 일정도 한 행으로 관리한다.

[일정](../src/main/java/dev/gamepulse/domain/GameEvent.java)의 시작 시각은 포함하고 종료 시각은 제외한다. 자정 종료라면 전날까지 표시한다. 조건부 종료 일정은 무기한 진행 중으로 추정하지 않는다. 취소가 확인된 경우에는 취소 상태가 우선한다. 날짜별 건수는 게임과 상태 조건을 적용한 뒤 계산한다.

[일정 관리 화면](../src/main/resources/templates/event-form.html)은 게임별 공식 공지 상세 링크와 공지에 적힌 서버 시간대를 입력받는다. [EventEditor](../src/main/java/dev/gamepulse/service/EventEditor.java)는 링크 형식과 시간 범위를 검사한다. 링크의 본문이나 일정의 사실 여부는 사용자가 확인한다. 서버가 입력 주소를 호출하지 않는다. 등록과 수정은 게임 행을 잠근 상태에서 제목과 시작이 같은 회차를 검사한다. 시작 시각이 없는 일정끼리는 서버 시작일을 비교한다.

수정·취소·복구는 화면을 열 때 받은 버전 번호와 DB 값이 일치해야 성공한다. 다른 탭의 변경이 먼저 저장되면 HTTP 409를 반환한다. 저장 후에는 해당 게임의 시작 월로 이동한다. 다른 출처에서의 브라우저 쓰기를 제한하지만 로그인과 사용자 격리가 없는 로컬 단일 사용자 기능이다.

### 이벤트 마감 알림

[DeadlineService](../src/main/java/dev/gamepulse/service/DeadlineService.java)는 관심 게임 중 진행 중인 회차에만 게임별 이벤트 분류를 적용한다. 종료 시각은 현재보다 늦고 설정한 시간 이내여야 한다. 시작 날짜만 공개했다면 해당 서버 날짜가 지나야 진행 중으로 판단한다. 미리보기와 발송은 같은 판단 함수를 쓴다.

[발송기](../src/main/java/dev/gamepulse/service/DeliveryService.java)는 앱을 시작하면 종료 시각이 가장 가까운 마감 알림부터 확인한다. 마감과 공지가 계속 준비돼 있으면 한 건씩 번갈아 선점한다. 한쪽에 보낼 건이 없으면 같은 회차에 다른 쪽을 확인한다. 마감은 종료 시각순, 공지는 다음 시도 시각순으로 처리한다.

- 선점에 성공해야 다음 우선순위가 바뀐다. 요청 제한으로 둘 다 대기하면 순서를 유지한다. 한 건의 재시도 예정 시각이 미래라면 그동안 다른 알림을 보낼 수 있다.
- 단일 앱의 발송기가 다음 순서만 메모리에 보관한다. 재시작하면 마감부터 확인하고, 발송 이력과 재시도·요청 제한 시각은 DB에서 다시 읽는다. 발송 순서를 결정하는 동기화 구역 밖에서 Discord를 호출한다.
- 마감 알림은 트랜잭션 안에서 일정을 잠그고 종료 시각별로 한 건을 선점한다. 제목 수정은 새 발송을 만들지 않는다. 종료 시각 변경, 취소, 만료, 관심 해제 또는 이벤트 분류 해제 시 기존 마감 재시도를 취소한다. 선점 후 이미 시작한 전송은 취소할 수 없다.

## 한국 iOS 버전 기록

공개 [Apple Lookup](https://developer.apple.com/library/archive/documentation/AudioVideo/Conceptual/iTuneSearchAPI/LookupExamples.html)에는 앱 버전 이력을 페이지 단위로 읽는 방법이 문서화돼 있지 않다. [App Store Connect 버전 목록](https://developer.apple.com/documentation/appstoreconnectapi/get-v1-apps-_id_-appstoreversions)은 [계정의 API 권한](https://developer.apple.com/help/app-store-connect/get-started/app-store-connect-api/)이 필요하다. 이 프로젝트는 타사 앱에 해당 권한을 가정하지 않는다.

[AppStoreHistoryService](../src/main/java/dev/gamepulse/service/AppStoreHistoryService.java)는 기존 공지의 앱 번호와 버전을 확인한 뒤 [수동 확인 자료](ERD.md)를 대조한다. 자동 수집 자료가 우선이고, 확인되지 않은 버전 번호를 생성하지 않는다. 두 버전 사이의 숫자가 건너뛰어도 실제 출시 여부를 추정하지 않는다. 수동 자료는 공지 저장과 알림 예약 경로에 들어가지 않는다.

## Steam 공지 복구

[SteamCollectionService](../src/main/java/dev/gamepulse/service/SteamCollectionService.java)는 게임별 최신 20건을 먼저 읽는다. 첫 정상 수집은 이 범위만 저장하고 알림을 예약하지 않는다. 이후 20건이 모두 이전 최신 게시 시각 이상이면 그 시각까지 [Steam API](https://partner.steamgames.com/doc/webapi/ISteamNews)를 추가 조회한다. 이전에 빈 목록으로 초기화한 게임은 저장된 글이 없으므로 조회 가능한 첫 글까지 확인한다.

- `enddate`는 지정한 초보다 이른 글을 요청한다. 가장 오래된 게시 초에 1을 더해 경계 초를 다시 읽고, 공지 ID로 중복을 제거한다. 추가 페이지에서는 기준 초보다 오래된 글을 제외한다.
- 게임당 한 주기에 50건씩 최대 4페이지를 추가 조회한다. 남은 구간을 공지와 함께 저장하고 다음 주기에는 최신 글부터 확인한 뒤 이어간다. 추가 요청이 실패하면 해당 게임의 이번 저장을 건너뛰어 이전 기준을 보존한다.
- 복구 요청이 더 과거로 이동하지 못하면 그 주기를 종료한다. 복구 위치가 남아 있으면 [수집 상태](API.md)에 누락 가능성을 표시한다. 신규 공지 저장 수와 실제 발송 수는 다를 수 있다.

## 운영 경계

- 공지 수집기는 게임과 입력별로 `CollectionMonitor`를 호출한다. 외부 조회와 공지 저장이 끝난 후 상태를 별도로 기록한다. 수집 실패 시 기존 성공 시각을 유지하고 상태 저장 장애로 공지를 다시 처리하지 않는다.
- [수집 상태 저장소](../src/main/java/dev/gamepulse/repository/CollectionStatusRepository.java)는 최신 상태와 실패·복구 이력을 한 트랜잭션으로 갱신한다. 같은 게임과 출처의 연속 실패는 한 행에 누적하며 다음 성공이 신규 공지 0건이어도 복구로 기록한다. 복구 후 30일이 지나면 조회에서 제외하고 다음 수집 성공 시 정리한다. 미복구 기록은 설정을 꺼도 남는다.
- `/collections`와 `/api/collections`는 현재 설정과 DB의 최근 완료 결과를 함께 읽는다. 게임 목록 조회나 DB 자체가 중단되면 실패 횟수를 기록하지 못할 수 있다. 복구 후 지연 표시와 앱 로그를 함께 확인한다.
- [수집 상태 서비스](../src/main/java/dev/gamepulse/service/CollectionStatusService.java)는 요청마다 같은 시각을 기준으로 각 입력의 상태를 판정한다. 화면의 필터별 건수와 표는 한 번 조회한 전체 목록에서 계산한다. API도 같은 조건을 적용한다. 실패 이력이 있어도 현재 꺼져 있거나 설정되지 않은 입력은 실패·지연 집계에서 제외한다.

- [엔드필드 한국어 약관](https://endfield.gryphline.com/ko-kr/protocol/terms_of_service)의 서비스 범위와 데이터 수집 제한을 고려해 홈페이지를 직접 순회하지 않는다. 별도로 준비한 로컬 RSS·Atom과 선택적으로 설정한 Google 알리미 피드에서 한국어 공식 공지 주소만 추린다. 검색 누락·지연이 있을 수 있고 제목이나 요약에 드러나지 않는 주제는 놓칠 수 있다.
- [피드 파서](../src/main/java/dev/gamepulse/external/EndfieldFeed.java)는 링크를 따라가지 않는다. XML 외부 엔티티와 DTD를 차단하고 피드당 1 MiB로 제한한다. 분류에 쓴 설명은 저장하지 않는다. 제목, 원문 번호, 원문 링크, 시각과 분류만 남긴다. 사용자별 피드 주소는 DB·로그에 기록하지 않는다.
- 최초 정상 입력은 입력 종류별로 저장만 한다. 유효한 빈 피드는 기준을 세우지만, 비어 있지 않은 피드에 유효한 항목이 하나도 없으면 실패로 처리한다. 같은 원문이 다른 입력에서 도착해도 새 알림을 만들지 않는다. 처음 저장한 제목과 분류는 유지된다.

- `GET /api/health`는 알림 테이블을 읽어 DB 응답과 적체를 확인한다. 외부 서비스에 요청하지 않는다. 발송 지연이 커지면 대상 변경, 429 응답과 발송기 로그를 함께 확인한다.
- 한 초에 공지가 50건 이상 몰리거나 공급자가 글을 삭제·지연 공개하면 빠지는 글이 있을 수 있다. 이전에 이미 놓친 모든 과거 구간을 역추적하지 않는다.
- Apple Lookup으로 한국 스토어의 최신 iOS 버전을 기본 1시간마다 확인한다. 게임 상세에서 웹 공지와 이벤트는 공식 사이트로 연결한다. 조회 사이에 여러 버전이 출시되면 중간 버전은 누락될 수 있다.
- 트레일러는 9개 게임의 선별 영상으로 시작한다. 키가 있으면 6시간마다 [게임에 등록한 채널](ERD.md)별로 [동영상 검색](https://developers.google.com/youtube/v3/docs/search/list)을 한 번씩 요청한다. 특정 영상의 공개 여부와 관계없이 검색할 수 있다. 한국에서 외부 재생 가능한 후보를 채널당 최대 12편 요청하고 응답의 채널 ID가 정확히 일치하는지 확인한다. 키워드 검색에는 오탐과 누락이 가능하다. 채널별 실패 시 이전 결과는 조회 후 24시간까지만 표시한다. 영상은 발송 대기열에 넣지 않는다.
- 검색 화면은 DB와 메모리만 읽는다. 브라우저가 외부 썸네일을 요청하고 재생을 선택하면 [개인정보 보호 강화 모드](https://support.google.com/youtube/answer/171780)의 내장 플레이어와 [YouTube IFrame API](https://developers.google.com/youtube/iframe_api_reference#Events)를 불러온다. 영상 파일은 저장하지 않는다.
- [재생창](../src/main/resources/static/trailers.js)은 비공개·삭제, 외부 재생 제한, 요청 출처 확인 실패와 자동 재생 차단을 구분한다. API가 차단되거나 12초간 상태를 확인할 수 없어도 플레이어와 원본 링크를 유지한다. 닫거나 전환하면 이전 플레이어를 정리하고 이전 영상에서 늦게 도착한 이벤트는 무시한다. 브라우저의 재생 오류는 DB의 삭제 근거로 사용하지 않는다.
- 기본 바인딩은 `127.0.0.1`이다. 같은 PC에서는 관심 목록이 공유된다. 공개 배포 전 사용자 인증, 리소스별 접근 권한, 사용자별 관심 목록과 알림 대상 분리, 비밀 관리, 로그 및 상태 API 접근 통제가 필요하다.

# GamePulse 데이터 모델

[아키텍처와 발송 상태 전이](ARCHITECTURE.md) · [API 명세](API.md) · [Flyway 마이그레이션](../src/main/resources/db/migration)

```mermaid
erDiagram
    games ||--o{ news_items : "공지"
    games ||--o{ game_events : "공식 일정"
    game_events {
        bigint game_id PK,FK
        varchar event_key PK "회차별 고정 키"
        varchar title
        varchar source_url "공식 공지"
        date notice_date "공식 페이지의 공지 날짜"
        varchar server_offset
        datetime starts_at "UTC"
        date starts_on "시각 미발표 시 서버 날짜"
        datetime ends_at "UTC"
        varchar end_note "종료 조건"
        boolean cancelled
        bigint revision "일정 변경 충돌 검사"
    }
    games ||--o{ app_store_history : "한국 스토어에서 확인한 날짜"
    app_store_history {
        bigint app_store_id PK,FK
        varchar version_number PK
        date store_date "스토어 표시일"
    }
    games ||--o{ collection_status : "게임과 입력별 최근 수집 결과"
    collection_status {
        bigint game_id PK,FK
        varchar source PK
        datetime last_attempt_at
        datetime last_success_at
        int consecutive_failures
        int added_count
    }
    collection_status ||--o{ collection_incidents : "출처별 연속 실패"
    collection_incidents {
        bigint id PK
        bigint game_id FK
        varchar source FK
        datetime first_failed_at
        datetime last_failed_at
        int failure_count
        datetime recovered_at
        tinyint open_marker
    }
    games ||--o{ official_feed_state : "공식 공지 입력별 동기화"
    official_feed_state {
        bigint game_id PK,FK
        varchar input_kind PK
        datetime first_seen_at
        datetime last_success_at
    }
    games ||--o{ trailers : "공식 영상"
    trailers {
        bigint id PK
        bigint game_id FK
        varchar video_id UK
        varchar title
        varchar category
    }
    games ||--o| favorite_games : "관심 등록"
    games ||--o| game_notification_preferences : "게임별 새 알림 분류"
    game_notification_preferences {
        bigint game_id PK,FK
        varchar categories "선택 코드 목록, 빈 문자열은 새 알림 끄기"
    }
    news_items |o--o{ notification_deliveries : "공지 알림"
    game_events |o--o{ notification_deliveries : "마감 알림"
    notification_deliveries {
        bigint id PK
        bigint news_item_id FK
        bigint event_game_id FK
        varchar event_key FK
        datetime deadline_at
        datetime event_queued_at
        boolean retry_cancelled
        varchar destination_key
        varchar status "PENDING, SENDING, SENT, FAILED, UNKNOWN, CANCELLED"
        int attempt_count
        datetime next_attempt_at
        datetime rate_limit_until
        datetime attempted_at
        datetime sent_at
        varchar last_error
    }
    favorite_games {
        bigint game_id PK,FK
    }
    games {
        bigint id PK
        varchar name
        bigint steam_app_id UK "다른 공급자를 위해 NULL 허용"
        bigint app_store_id UK "한국 스토어 앱 번호"
        varchar official_news_url "공식 홈페이지 공지 링크"
        varchar youtube_channel_id "확인한 공식 채널 ID, 미등록 시 NULL"
        boolean steam_initialized
        bigint steam_recovery_since "복구할 최초 게시 초"
        bigint steam_recovery_before "다음 Steam enddate"
        datetime created_at
        datetime updated_at
    }
    news_items {
        bigint id PK
        bigint game_id FK
        varchar source
        varchar external_id
        varchar title
        varchar source_url
        varchar official_topics "공식 공지 분류 코드 목록"
        datetime published_at
        datetime collected_at
        datetime revised_at "마지막 변경 감지 시각"
        int revision_count "감지한 변경 횟수"
        varchar previous_title "마지막 변경 직전 제목"
        varchar source_check "사용자가 직접 확인한 결과"
        datetime source_checked_at "기록 시각 UTC"
        boolean alerts_managed "엔드필드 검색 피드 우선"
    }
```

- [V15](../src/main/resources/db/migration/V15__game_events.sql)는 엔드필드 아시아 서버의 [버전 공지](https://endfield.gryphline.com/ko-kr/news/0740), [선물 정리 이벤트](https://endfield.gryphline.com/ko-kr/news/1318), [사전 예약](https://endfield.gryphline.com/ko-kr/news/8984)에서 직접 확인한 회차를 담는다. 공지 한 건에 여러 회차가 있어 게임과 회차 키를 묶어 식별한다. 한 회차의 일정이 바뀌면 같은 키로 수정한다. 시작 시각과 서버 날짜 중 하나, 종료 시각과 종료 조건 중 하나를 기록한다.
- [V19](../src/main/resources/db/migration/V19__cancel_discord_retry.sql)의 `retry_cancelled`는 관심 해제 시 발송 중인 요청이 재시도를 예약하지 못하도록 한다. 이미 전송한 요청의 성공 여부와 요청 제한 시간은 보존한다.
- [V18](../src/main/resources/db/migration/V18__collection_incidents.sql)은 게임·출처·`open_marker`를 유일하게 유지한다. 미복구는 1, 복구 완료는 NULL이므로 여러 번 복구된 뒤에도 미복구 행은 같은 출처에 최대 한 건이다. 입력 주소, 응답 본문과 예외 내용은 이력에 저장하지 않는다.
- [V17](../src/main/resources/db/migration/V17__event_reminders.sql)은 하나의 발송 기록이 공지 또는 이벤트 중 하나만 가리키도록 제한한다. 마감 알림은 게임·회차·종료 시각·발송 대상 조합을 유일하게 유지한다. 종료가 변경되어도 기존 기록의 종료 시각은 보존한다.
- [V16](../src/main/resources/db/migration/V16__event_revision.sql)은 모든 일정에 `revision`을 0으로 초기화한다. 수정·취소·복구에 성공할 때마다 1씩 올린다. 공지의 `revision_count`와 독립적으로 관리한다. 취소한 일정도 기존 게임과 회차 키를 유지한다.
- V12의 `app_store_history`에는 [엔드필드](https://apps.apple.com/kr/app/id6752642477), [원신](https://apps.apple.com/kr/app/id1517783697), [붕괴: 스타레일](https://apps.apple.com/kr/app/id1599719154), [명조](https://apps.apple.com/kr/app/id6475033368)의 한국 스토어에서 직접 확인한 버전 번호와 표시일 일부를 담았다. 앱 번호와 버전 번호가 복합 기본 키다. 날짜에는 시각이나 시간대를 덧붙이지 않는다. 추후 보완은 새 마이그레이션으로 추가한다.

- V11의 `game_notification_preferences`는 게임마다 최대 한 행이다. 행이 없으면 기본 분류를 따르고, 빈 문자열이면 새 알림을 끈다. 그 외에는 검증된 분류 코드를 쉼표로 구분해 저장한다. 관심 등록과 독립적이므로 관심 해제 후에도 설정은 유지된다.

- V10은 기존 공지의 변경 감지 횟수를 0으로 시작한다. `revised_at`과 `previous_title`은 최초 저장 시 NULL이다. 변경 시 기존 행을 갱신해 내부 ID와 알림의 외래 키를 보존한다. `alerts_managed`는 검색 피드에서 확인한 엔드필드 글을 로컬 표본이 다시 덮어쓰지 않도록 한다. 해당 출처를 판별할 수 없는 과거 행은 기본값 false에서 시작한다.
- [V14](../src/main/resources/db/migration/V14__manual_source_check.sql)의 CHECK 제약은 확인 결과와 시각을 함께 저장하거나 함께 비우도록 한다. 확인 가능한 출처와 결과 코드도 검사한다. 로컬 단일 사용자의 마지막 기록만 보관한다.

- V9의 두 복구 열은 Unix 초 단위로 저장한다. `steam_recovery_since`는 포함하는 하한, `steam_recovery_before`는 제외하는 상한이다. 복구할 구간이 없으면 두 열 모두 NULL이다. 공지·발송 예약과 같은 트랜잭션에서 바뀐다.

- V8의 `collection_status`는 게임과 입력별로 최근 완료 결과 한 행을 유지한다. `added_count`는 실패하면 NULL이고 성공하면 0 이상이다. 엔드필드의 로컬 입력과 원격 검색을 분리해 한쪽 장애를 확인할 수 있다. 알림을 시작하는 첫 성공 기준은 계속 V7의 `official_feed_state`가 관리한다.

- [Steam ISteamNews](https://partner.steamgames.com/doc/webapi/ISteamNews)는 앱 단위로 조회되며 문서에서 `gid`의 앱 간 유일성을 보장하지 않는다. 한 공지가 여러 게임에 올라올 수 있어 `(game_id, source, external_id)` 조합에 UNIQUE를 건다. 숫자 범위 손실을 피하려고 `gid`는 문자열로 보존한다.
- `published_at`은 출처의 게시 시각, `collected_at`은 최초 저장 시각이다. 모두 UTC로 보관한다. 최신순 정렬은 게시 시각과 내부 ID를 사용한다.
- 게임이나 출처가 다르면 외부 ID가 같아도 다른 공지다. 발송 예약도 세 열을 모두 비교한다. 한국 App Store는 `source=APP_STORE_KR`, `external_id=앱번호:버전`을 사용한다. 첫 출시 정보는 기준으로만 저장하며 이후에는 기존 최신 출시 시각보다 늦은 버전만 처리한다. `steam_initialized`는 Steam 전용이다.
- V6은 기존 게임을 유지하고 한국 App Store 게임 4종과 직접 선정한 트레일러 정보를 추가한다. 영상 행은 출처별 앱 번호로 게임을 찾는다. YouTube API가 돌려준 추가 검색 결과는 메모리에서만 다룬다.
- [V13](../src/main/resources/db/migration/V13__official_youtube_channels.sql)은 [엔드필드](https://www.youtube.com/@arknightsendfieldKR), [원신](https://www.youtube.com/@Genshinimpact_KR), [스타레일](https://www.youtube.com/@Honkaistarrail_kr), [명조](https://www.youtube.com/@WW_KR_Official)의 한국 공식 채널 ID를 게임에 연결한다. 선별 영상의 게시자 주소와 해당 채널이 제공한 RSS 링크의 `channel_id`를 대조했다. 채널이 바뀌면 재확인 후 새 마이그레이션으로 변경한다.
- 제목과 원문 URL을 수집하며 본문과 요약은 저장하지 않는다.
- V7에서 한국 엔드필드 공지는 `ENDFIELD_KR`과 원문 번호로 식별한다. 번호의 앞자리 0도 보존한다. 로컬 파일과 원격 피드는 첫 동기화 기준을 따로 두며 같은 원문은 한 번만 저장한다. `official_topics`에는 미리 정한 분류 코드만 쉼표로 구분해 기록한다. 한 글에 여러 분류가 있어도 공지와 대상별 발송은 각각 한 건이다.
- 게임별 첫 정상 Steam 수집은 기존 공지 적재로 처리한다. V5 적용 시 이미 Steam 공지가 있는 게임은 초기화된 것으로 간주한다. 이후 게임 행을 잠그고 기존 외부 ID를 확인한 뒤 새 공지와 발송 대기 행을 같은 트랜잭션에 기록한다.
- `(news_item_id, destination_key)`가 UNIQUE다. 대상은 Discord 웹훅의 숫자 ID로 구분하며 URL이나 토큰은 저장하지 않는다. 관심 해제 시 대기 및 재시도 예정 건은 취소한다.
- 발송 직전 `PENDING` 또는 재시도 가능한 `FAILED`를 `SENDING`으로 바꾸고 커밋한다. 응답에 따라 `SENT`, `FAILED`, `UNKNOWN`으로 마무리한다. 결과를 확인할 수 없는 요청이나 2분 넘게 남은 `SENDING`은 중복 위험 때문에 자동 재전송하지 않는다. 외부 HTTP 요청과 MySQL 커밋은 원자적으로 처리할 수 없다.
- 로컬 단일 사용자 모드에서는 게임당 관심 등록이 최대 한 건이므로 `favorite_games.game_id`를 기본 키와 외래 키로 함께 쓴다. 해제하면 관심 관계만 지우고 공지는 보존한다. 다중 사용자 모드로 전환하기 전에는 사용자 ID와 게임 ID의 복합 키 및 사용자별 접근 검사를 도입한다.

| 인덱스 | 열 | 주 용도 |
| --- | --- | --- |
| `idx_news_latest` | published_at, id | 동일 시각에도 순서가 일정한 최신 목록 |
| `idx_delivery_due` | destination_key, status, next_attempt_at | 대상별 발송 및 재시도 후보 조회 |
| `idx_delivery_limit` | destination_key, rate_limit_until | 대상별 호출 제한 시간 확인 |

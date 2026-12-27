# GamePulse 데이터 모델 (Phase 0~3)

```mermaid
erDiagram
    games ||--o{ news_items : "공지"
    games ||--o| favorite_games : "관심 등록"
    news_items ||--o{ notification_deliveries : "대상별 알림"
    notification_deliveries {
        bigint id PK
        bigint news_item_id FK
        varchar destination_key
        varchar status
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
        boolean steam_initialized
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
        datetime published_at
        datetime collected_at
    }
```

- [Steam ISteamNews](https://partner.steamgames.com/doc/webapi/ISteamNews)는 앱 단위로 조회되며 문서에서 `gid`의 앱 간 유일성을 보장하지 않는다. 한 공지가 여러 게임에 올라올 수 있어 `(game_id, source, external_id)` 조합에 UNIQUE를 건다. 숫자 범위 손실을 피하려고 `gid`는 문자열로 보존한다.
- `published_at`은 Steam 게시 시각, `collected_at`은 최초 저장 시각이다. 모두 UTC로 보관한다. 최신순 정렬은 게시 시각과 내부 ID를 사용한다.
- 제목과 원문 URL을 수집하며 본문과 요약은 저장하지 않는다.
- 게임별 첫 정상 수집은 기존 공지 적재로 처리한다. V5 적용 시 이미 Steam 공지가 있는 게임은 초기화된 것으로 간주한다. 이후 게임 행을 잠그고 기존 외부 ID를 확인한 뒤 새 공지와 발송 대기 행을 같은 트랜잭션에 기록한다.
- `(news_item_id, destination_key)`가 UNIQUE다. 대상은 Discord 웹훅의 숫자 ID로 구분하며 URL이나 토큰은 저장하지 않는다. 관심 해제 시 대기 및 재시도 예정 건은 취소한다.
- 발송 직전 `PENDING` 또는 재시도 가능한 `FAILED`를 `SENDING`으로 바꾸고 커밋한다. 응답에 따라 `SENT`, `FAILED`, `UNKNOWN`으로 마무리한다. 결과를 확인할 수 없는 요청이나 2분 넘게 남은 `SENDING`은 중복 위험 때문에 자동 재전송하지 않는다. 외부 HTTP 요청과 MySQL 커밋은 원자적으로 처리할 수 없다.
- 로컬 단일 사용자 모드에서는 게임당 관심 등록이 최대 한 건이므로 `favorite_games.game_id`를 기본 키와 외래 키로 함께 쓴다. 해제하면 관심 관계만 지우고 공지는 보존한다. 다중 사용자 모드로 전환하기 전에는 사용자 ID와 게임 ID의 복합 키 및 사용자별 접근 검사를 도입한다.

# GamePulse 데이터 모델 (Phase 0~2)

```mermaid
erDiagram
    games ||--o{ news_items : "공지"
    games ||--o| favorite_games : "관심 등록"
    favorite_games {
        bigint game_id PK,FK
    }
    games {
        bigint id PK
        varchar name
        bigint steam_app_id UK "다른 공급자를 위해 NULL 허용"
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
- 제목과 원문 URL만 수집한다. 본문과 요약, 알림 이력은 이번 범위에서 제외한다.
- 로컬 단일 사용자 모드에서는 게임당 관심 등록이 최대 한 건이므로 `favorite_games.game_id`를 기본 키와 외래 키로 함께 쓴다. 해제하면 관심 관계만 지우고 공지는 보존한다. 다중 사용자 모드로 전환하기 전에는 사용자 ID와 게임 ID의 복합 키 및 사용자별 접근 검사를 도입한다.

# GamePulse 데이터 모델 (Phase 0~1)

```mermaid
erDiagram
    games ||--o{ news_items : "공지"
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
- 제목과 원문 URL만 수집한다. 본문과 요약, 관심 게임, 알림 이력은 이번 범위에서 제외한다.

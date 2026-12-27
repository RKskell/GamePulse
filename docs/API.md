# GamePulse REST API

로컬 단일 사용자용 JSON API다. 게임을 지정할 때는 `GET /api/games`에서 받은 내부 `id`를 사용한다. Steam App ID와 구분한다. 강제 수집과 Webhook 설정을 변경하는 HTTP 경로는 없다.

| 메서드 | 경로 | 선택 쿼리 | 성공 응답 |
| --- | --- | --- | --- |
| GET | `/api/games` | `q` | 200 · 이름순 게임 배열 |
| GET | `/api/games/{id}` | — | 200 · 게임 한 건 |
| GET | `/api/news` | `q`, `gameId`, `favoritesOnly`, `page`, `size` | 200 · 공지 배열 |
| GET | `/api/games/{id}/news` | `q`, `page`, `size` | 200 · 해당 게임 공지 배열 |
| GET | `/api/favorites` | — | 200 · 관심 게임 배열 |
| POST | `/api/favorites/{gameId}` | — | 204 · 관심 등록 |
| DELETE | `/api/favorites/{gameId}` | — | 204 · 관심 해제 |
| GET | `/api/health` | — | 200 · DB 조회 및 알림 집계 |

- ID는 양의 정수다. `q`는 최대 100자이며 양쪽 공백을 제거하고 대소문자를 구분하지 않는다. 게임 목록에서는 이름, 공지 목록에서는 제목에 포함된 문자열을 찾는다.
- `favoritesOnly`의 기본값은 `false`다. 필터를 함께 지정하면 모두 일치해야 한다. 결과가 없으면 빈 배열을 돌려준다.
- 공지는 게시 시각과 내부 ID의 내림차순이다. `page`는 0~1,000,000(기본 0), `size`는 1~100(기본 20)이다. 전체 건수는 응답에 포함하지 않는다.
- 관심 변경에는 요청 본문이 필요 없다. 같은 요청을 반복해도 결과가 같다. 성공 응답에는 본문이 없다.

## 응답 예시

`GET /api/games?q=dota`의 예시다. 실제 내부 ID는 환경에 따라 다를 수 있다. Steam에 연결되지 않은 게임은 `steamAppId`가 `null`일 수 있다.

```json
[{"id":2,"name":"Dota 2","steamAppId":570}]
```

`GET /api/news?gameId=2&q=update&page=0&size=1`의 예시다. `publishedAt`은 원본 게시 시각이고 `collectedAt`은 첫 저장 시각이다. 외부 ID는 문자열이다.

```json
[{
  "id": 42, "gameId": 2, "gameName": "Dota 2", "steamAppId": 570,
  "source": "STEAM", "externalId": "123456789",
  "title": "Update", "sourceUrl": "https://example.org/update",
  "publishedAt": "2026-01-01T00:00:00Z", "collectedAt": "2026-01-01T00:10:00Z"
}]
```

## 상태 확인

`GET /api/health`는 결과를 캐시하지 않는다. `UP`은 앱이 DB의 알림 테이블을 읽었다는 뜻이다. Steam과 Discord의 연결이나 스케줄러 동작을 보장하지 않는다.

```json
{
  "status": "UP",
  "discordEnabled": false,
  "queue": {"scheduled":0, "sending":0, "failed":0, "unknown":0, "oldestDueSeconds":null}
}
```

| 필드 | 의미 |
| --- | --- |
| `discordEnabled` | 자동 발송 설정 |
| `scheduled` | 첫 발송 또는 재시도 시각이 지정된 건수. 미래 예약 포함 |
| `sending` | 선점 후 결과 기록 전인 건수 |
| `failed` | 추가 재시도 계획이 없는 실패 건수 |
| `unknown` | 발송 결과를 확정할 수 없는 건수 |
| `oldestDueSeconds` | 가장 이른 예약 시각이 지난 뒤의 초 수. 기한이 된 예약이 없으면 `null` |

모든 대상의 이력을 합산한다. 이전 대상의 예약과 과거의 실패도 포함한다. 429로 대기하는 동안에도 지연 시간이 늘어날 수 있다.

## 오류

잘못된 입력은 400, 없는 게임이나 경로는 404, 지원하지 않는 메서드는 405(`Allow` 헤더 포함), DB 연결 실패나 쿼리 시간 초과는 503으로 응답한다. 요청 검증과 경로 오류, DB 연결 장애는 아래 형식을 사용한다. 다른 출처에서 관심 목록을 변경하는 브라우저 요청은 CORS 처리 단계에서 403으로 거절될 수 있다.

```json
{"status":404,"message":"등록된 게임을 찾을 수 없습니다."}
```

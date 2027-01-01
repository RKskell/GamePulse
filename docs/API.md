# GamePulse REST API

로컬 단일 사용자용 JSON API다. 게임을 지정할 때는 `GET /api/games`에서 받은 내부 `id`를 사용한다. Steam App ID와 구분한다. 강제 수집과 Webhook 설정을 변경하는 HTTP 경로는 없다.

| 메서드 | 경로 | 선택 쿼리 | 성공 응답 |
| --- | --- | --- | --- |
| GET | `/api/games` | `q` | 200 · 이름순 게임 배열 |
| GET | `/api/games/{id}` | — | 200 · 게임 한 건 |
| GET | `/api/events` | `month`, `day`, `gameId`, `state` | 200 · 해당 기간과 겹치는 일정 배열 |
| GET | `/api/news` | `q`, `gameId`, `favoritesOnly`, `officialTopic`, `sourceCheck`, `checkedThrough`, `page`, `size` | 200 · 공지 배열 |
| POST | `/api/news/{id}/source-check` | `revision`, `check` | 204 · 직접 확인 결과 저장 |
| DELETE | `/api/news/{id}/source-check` | `revision` | 204 · 직접 확인 결과 초기화 |
| GET | `/api/trailers` | `q`, `gameId`, `favoritesOnly` | 200 · 트레일러 배열 |
| GET | `/api/games/{id}/news` | `q`, `officialTopic`, `sourceCheck`, `checkedThrough`, `page`, `size` | 200 · 해당 게임 공지 배열 |
| GET | `/api/games/{id}/ios-versions` | — | 200 · 한국 iOS 자동 수집 기록과 수동 확인 자료 |
| GET | `/api/favorites` | — | 200 · 관심 게임 배열 |
| POST | `/api/favorites/{gameId}` | — | 204 · 관심 등록 |
| DELETE | `/api/favorites/{gameId}` | — | 204 · 관심 해제 |
| GET | `/api/health` | — | 200 · DB 조회 및 알림 집계 |
| GET | `/api/collections` | `state` | 200 · 게임과 입력별 최근 공지 수집 결과 |
| GET | `/api/collections/history` | `gameId`, `source`, `state`, `page`, `size` | 200 · 연속 실패와 복구 이력 |
| GET | `/api/notifications/queue` | `scope`, `page`, `size` | 200 · Discord 발송 대상별 대기열 진단 |
| GET | `/api/notifications/deadlines` | `hours` | 200 · 관심 게임의 마감 알림 대상과 사유 |
| GET | `/api/notifications/deliveries` | `gameId`, `status`, `page`, `size` | 200 · 발송 결과와 다음 페이지 여부 |

- ID는 양의 정수다. `q`는 최대 100자이며 양쪽 공백을 제거하고 대소문자를 구분하지 않는다. 게임 목록에서는 이름, 공지 목록에서는 제목에 포함된 문자열을 찾는다.
- `favoritesOnly`의 기본값은 `false`다. 필터를 함께 지정하면 모두 일치해야 한다. 결과가 없으면 빈 배열을 돌려준다.
- 공지는 게시 시각과 내부 ID의 내림차순이다. `page`는 0~1,000,000(기본 0), `size`는 1~100(기본 20)이다. 전체 건수는 응답에 포함하지 않는다.
- 관심 변경에는 요청 본문이 필요 없다. 같은 요청을 반복해도 결과가 같다. 성공 응답에는 본문이 없다.

## 응답 예시

`GET /api/games?q=dota`의 예시다. 실제 내부 ID는 환경에 따라 다를 수 있다. Steam에 연결되지 않은 게임은 `steamAppId`가 `null`일 수 있다.

```json
[{"id":2,"name":"Dota 2","steamAppId":570,"appStoreId":null,"officialNewsUrl":null}]
```

`GET /api/news?gameId=2&q=update&page=0&size=1`의 예시다. `publishedAt`은 원본 게시 시각이고 `collectedAt`은 첫 저장 시각이다. 외부 ID는 문자열이다.

```json
[{
  "id": 42, "gameId": 2, "gameName": "Dota 2", "steamAppId": 570,
  "source": "STEAM", "category": "UPDATE", "categories": ["UPDATE"], "externalId": "123456789",
  "title": "Update", "sourceUrl": "https://example.org/update",
  "publishedAt": "2026-01-01T00:00:00Z", "collectedAt": "2026-01-01T00:10:00Z",
  "revisedAt": "2026-01-01T01:10:00Z", "revisionCount": 1, "previousTitle": "Update preview",
  "sourceCheck": "VISIBLE", "sourceCheckedAt": "2026-01-01T02:00:00Z"
}]
```

게임의 `appStoreId`는 한국 스토어 조회에 쓰는 앱 번호이며 `officialNewsUrl`은 공식 공지 목록으로 연결된다. `STEAM`은 제목으로 분류하고 `APP_STORE_KR`은 업데이트로 표시한다.

### 수정된 공지

같은 게임·출처·외부 ID의 공지가 다시 수집되면 제목, 원문 링크, 엔드필드 주제의 변경을 반영한다. 검색과 분류 필터는 현재 값으로 동작한다. 게시 시각과 첫 저장 시각, 정렬 기준은 유지된다.

- `revisionCount`는 변경을 감지한 횟수다. 한 번에 여러 필드가 바뀌어도 1만 증가한다. 초기값은 0이다.
- `revisedAt`은 GamePulse가 마지막 변경을 확인한 UTC 시각이다. 변경을 확인한 적이 없으면 `null`이다. 공급자가 글을 편집한 실제 시각과 다를 수 있다.
- `previousTitle`은 마지막 변경에서 제목이 달라진 경우에만 직전 제목을 담는다. 그 밖에는 `null`이다. 수정은 `/api/collections`의 `addedCount`에 포함하지 않는다.

### 직접 확인한 원문 상태

Steam과 엔드필드 공식 공지의 최신 수동 확인 결과다. `sourceCheckedAt`은 서버에서 결과를 저장한 UTC 시각이다. 미확인, 기록 초기화, 원문 URL 변경, App Store 버전 항목에서는 두 필드 모두 `null`이다. 조회는 외부 요청을 보내지 않는다.

| check | 원문에서 확인한 내용 |
| --- | --- |
| VISIBLE | 글을 열 수 있음 |
| REMOVAL_NOTICE | 게시자가 삭제 안내를 명시함 |
| NOT_FOUND | 페이지를 찾을 수 없음 |
| RESTRICTED | 로그인 등 접근 제한 |
| UNREACHABLE | 연결 실패 |

두 공지 조회 API에서 `sourceCheck`로 위 결과 중 하나를 선택하고, `checkedThrough`로 마지막 확인일의 상한을 정할 수 있다. 두 조건은 따로 사용하거나 조합한다. 결과는 확인 시각이 오래된 순이며 동률이면 게시 시각, 공지 ID 내림차순이다.

- `GET /api/news?sourceCheck=UNREACHABLE&checkedThrough=2026-12-31`은 한국 시간으로 12월 31일까지 마지막으로 연결 실패를 기록한 글을 반환한다. 날짜는 1900~9998년의 유효한 YYYY-MM-DD 형식이다.
- `GET /api/news?sourceCheck=UNCHECKED`는 기록이 없는 Steam·엔드필드 공식 공지만 최신순으로 조회한다. 이 값은 조회 전용이며 날짜와 함께 지정하거나 저장하면 400이다.
- 둘 다 생략하면 App Store를 포함한 기존 게시일 최신순을 유지한다. 잘못된 결과 코드와 날짜는 400이다.

예를 들어 위 공지의 직접 확인 결과는 `POST /api/news/42/source-check?revision=1&check=VISIBLE`로 저장하고 `DELETE /api/news/42/source-check?revision=1`로 지운다. 공지와 알림 이력은 보존한다. `revision`에는 화면을 열었을 때 받은 `revisionCount`를 전달한다. 같은 공지 버전에서는 마지막으로 저장한 결과가 남는다.

잘못된 값이나 필수 값 누락은 400, 다른 출처에서의 브라우저 쓰기는 403, 해당 버전으로 저장 가능한 공지가 없으면 409로 응답한다. 409일 때는 공지 ID와 출처를 확인하고 새로 조회한 원문을 다시 확인한다.

### 이벤트 캘린더

`GET /api/events?month=2027-01&day=1`은 1월 1일과 겹치는 일정을 반환한다. `month`는 1900-01부터 9998-12까지이며 생략 시 한국 시간으로 이번 달이다. `day`를 생략하면 한 달 전체를 조회한다. 존재하지 않는 날짜, 잘못된 형식이나 상태는 400, 없는 게임은 404다.

2026년 12월 30일에 조회한 일정 한 건의 예시다.

```json
{
  "gameId": 6, "gameName": "명일방주: 엔드필드", "eventKey": "supply-2",
  "title": "이성 보급 · 2차", "state": "UPCOMING",
  "sourceUrl": "https://endfield.gryphline.com/ko-kr/news/0740",
  "noticeDate": "2026-11-25", "serverOffset": "+08:00",
  "startsAt": "2026-12-30T20:00:00Z", "startsOn": null,
  "endsAt": "2027-01-06T20:00:00Z", "endNote": null
}
```

- `noticeDate`는 원문 공지 날짜다. 일정에는 정확한 시작·종료 시각을 UTC로 담는다. 시작 날짜만 공개되면 `startsOn`에 해당 서버 날짜를 넣고, 종료 조건만 공개되면 `endNote`에 기록한다. 이때 대응하는 시각은 null이다.
- `state`는 조회 순간의 진행 상태다. 선택한 날짜는 일정과 겹치는지 판단할 때 쓴다. 결과는 진행 중(ONGOING), 예정(UPCOMING), 시간 확인 필요(UNCERTAIN), 종료(ENDED), 취소(CANCELLED) 순이며 같은 상태에서는 시작일 순이다.
- 시작 시각을 모르면 서버 시작일 당일은 UNCERTAIN이다. 종료 조건만 있는 일정은 시작일에만 표시하고 시작 후 종료 확인 전까지 UNCERTAIN으로 둔다. 정확한 종료 시각은 진행 기간에서 제외한다.

### iOS 버전 기록

`GET /api/games/{id}/ios-versions`는 DB에 있는 기록을 최신 날짜순으로 반환한다. 요청 시 Apple에 접속하지 않는다. `gameId`는 내부 게임 번호이고 `storeUrl`은 한국 App Store 원문 링크다. App Store에 연결되지 않은 게임의 경우 링크는 `null`이며 `versions`는 빈 배열이다. 존재하지 않는 게임은 404다.

- `observedCount`는 자동 수집한 버전 수다. `origin=LOOKUP`이면 `publishedAt`과 `collectedAt`은 공지 API와 같은 UTC 시각이고 `storeDate`는 `null`이다.
- `referenceOnlyCount`는 자동 수집 기록과 겹치지 않는 수동 확인 버전 수다. `origin=STORE_HISTORY`이면 스토어 표시일 `storeDate`만 있고 두 시각은 `null`이다. 이 수에는 앱 모니터링 시작 전 버전도 포함될 수 있다.
- `versions`의 `version`은 문자열이다. 같은 앱의 동일 버전이 양쪽에 있으면 자동 수집 기록만 표시한다. 공식 전체 이력이나 누락 건수를 보장하지 않는다.

### 엔드필드 공식 공지

`ENDFIELD_KR`은 RSS·Atom 입력에 포함된 한국어 공식 홈페이지 원문 링크다. `externalId`는 원문 경로의 문자열로 앞자리 0도 포함한다. `publishedAt`은 입력 피드의 시각으로, 검색 알림의 경우 홈페이지 게시 시각과 다를 수 있다. `categories`는 한 글의 전체 분류이며 기존 `category`는 배열의 첫 항목이다.

`GET /api/news?officialTopic=CHARACTER`는 신규 캐릭터 소식만 반환한다. 필터는 공식 공지에만 적용하며 `MAINTENANCE`(점검), `CHARACTER`(신규 캐릭터), `EVENT`(이벤트), `UPDATE`(업데이트), `NEWS`(기타) 중 하나를 지정한다. `favoritesOnly=true`나 제목 검색과 조합할 수 있다. 두 주제에 걸친 공지는 두 검색에서 모두 찾을 수 있지만 한 응답에 한 번만 나타난다.

### 트레일러

`GET /api/trailers?q=Endfield` 응답 예시다. 게임 이름·제목·분류에서 대소문자를 구분하지 않고 검색한다. 영상 목록은 페이지 구분 없이 반환하며 관심 게임 필터도 지원한다.

```json
[{
  "gameId":6, "gameName":"명일방주: 엔드필드", "videoId":"qZijew4BVvs",
  "title":"정식 출시 PV · Back to Endfield", "category":"출시",
  "publishedAt":null, "watchUrl":"https://www.youtube.com/watch?v=qZijew4BVvs"
}]
```

YouTube Data API로 조회한 영상은 게시 시각 내림차순, 직접 선별한 영상은 등록 순으로 이어진다. 같은 영상 ID는 한 번만 반환한다. 직접 선별한 영상에는 게시 시각을 추정해 넣지 않으므로 `publishedAt`이 `null`이다. 검색할 때마다 외부 API를 호출하지 않는다.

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

## Discord 대기열 진단

`GET /api/notifications/queue?scope=CURRENT&page=0&size=20`은 현재 웹훅에 예약된 알림과 결과를 기다리는 발송 건을 조회한다. [대기열 진단 화면](http://127.0.0.1:8080/settings/notifications/queue)과 같은 읽기 전용 조회다. 발송, 재예약, 상태 변경이나 Discord 호출을 하지 않는다. 응답은 캐시하지 않는다.

| `scope` | 조회 대상 |
| --- | --- |
| 생략 | 전체 대기열 |
| `CURRENT` | 자동 발송을 켠 상태에서 현재 웹훅과 일치하는 건 |
| `PREVIOUS` | 자동 발송을 켠 상태에서 현재 웹훅과 일치하지 않는 모든 건 |
| `DISABLED` | 자동 발송을 끈 상태의 전체 대기열 |

- `asOf`는 조회 시각이다. `enabled`와 `remindersEnabled`는 각각 자동 발송과 마감 알림 활성 여부다. `limitedUntil`은 현재 대상의 요청 제한이 끝나는 시각이며 제한이 없거나 발송이 꺼져 있으면 null이다. API의 시각은 UTC다.
- `groups`는 필터와 무관한 전체 집계다. 발송을 켜면 현재·이전 두 그룹, 끄면 대상 구분 없이 한 그룹만 제공한다. `scheduled`는 최초 대기 `pending`과 재시도 `retry`의 합이며 `sending`은 별도다. `earliestAt`은 가장 이른 예약 시각이다. `due`는 예약 시각이 지난 건수로, 보류 중인 예약도 센다.
- `items`는 선택한 그룹의 알림을 예약 시각순으로 제공한다. 발송 중이면 시도 시각을 쓴다. 실제 발송기는 공지와 마감 알림이 모두 준비되어 있으면 한 건씩 번갈아 처리하므로 표시 순서와 발송 순서가 다를 수 있다. 완료·최종 실패·결과 불명·취소는 발송 결과에서 확인한다. 웹훅 주소, 대상 키, 내부 오류 문자열은 반환하지 않는다.
- `page`는 0~1,000,000, `size`는 1~100이며 기본값은 각각 0과 20이다. 다음 페이지 여부는 `hasNext`로 확인한다. 해당 그룹이 없으면 빈 목록, 잘못된 필터나 범위는 400을 반환한다.

### 공지 수집 상태

`latestOnly`가 `true`인 App Store 입력은 매번 최신 버전 한 건만 확인한다. 수집 성공은 중간 버전을 모두 확보했다는 의미가 아니다.

`GET /api/collections`는 수집을 실행하지 않고 현재 설정과 최근 완료 결과를 배열로 반환한다. 화면은 [수집 상태](http://127.0.0.1:8080/collections)에서 확인한다.

`GET /api/collections?state=ISSUES`는 최근 수집이 실패했거나 갱신이 지연된 입력만 반환한다. 같은 게임이라도 출처가 다르면 별도 항목이다. 응답 순서는 전체 목록과 같고 일치하는 입력이 없으면 빈 배열을 반환한다.

| 조회 조건 | 포함되는 상태 |
| --- | --- |
| 생략 또는 `ALL` | 전체 |
| `ISSUES` | `FAILED`, `STALE` |
| `FAILED` | 실패 |
| `STALE` | 지연 |

다른 필터 값은 400을 반환한다. `ISSUES`와 `ALL`은 조회 조건으로만 사용한다.

- `gameId`, `gameName`, `source`로 대상을 식별한다. `STEAM`, `APP_STORE_KR`, `ENDFIELD_LOCAL`, `ENDFIELD_ALERTS`로 구분한다.
- `state`는 꺼짐 `DISABLED`, 입력 미설정 `UNCONFIGURED`, 첫 완료 대기 `WAITING`, 최근 실패 `FAILED`, 마지막 성공 후 주기의 두 배 초과 `STALE`, 성공 `SUCCESS` 순으로 판정한다.
- `lastAttemptAt`은 마지막으로 끝난 작업의 시작 시각, `lastSuccessAt`은 마지막 성공 시각이다. 둘 다 UTC이며 기록이 없으면 `null`이다. `consecutiveFailures`는 연속 실패 횟수다.
- `addedCount`는 마지막 작업에서 새로 저장한 공지 수다. 중복만 있으면 0이고 작업 실패나 기록 부재 시 `null`이다. 설정을 끄더라도 이전 결과는 보존한다.
- `recoveryPending`은 Steam에서 확인할 이전 구간이 DB에 남아 있는지 나타낸다. 마지막 시도가 `SUCCESS`여도 값이 `true`라면 추가 복구가 필요하다. 다른 출처에서는 `false`다.

## 수집 실패·복구 이력

`GET /api/collections/history?source=STEAM&state=RECOVERED&page=0&size=20`은 최근 30일 안에 복구된 Steam 수집 실패를 마지막 실패 시도 최신순으로 반환한다. [이력 화면](http://127.0.0.1:8080/collections/history)에서도 같은 조건을 사용할 수 있다.

- `gameId`와 `source`는 수집 상태와 같은 값이다. `state`는 미복구 `OPEN`, 복구 완료 `RECOVERED` 중 하나다. 생략하면 두 상태를 함께 조회한다. 미복구 이력에는 기한이 없다.
- 응답은 `items`, `page`, `hasNext`로 구성한다. 페이지는 0부터 1,000,000까지, 크기는 1~100이며 기본 20건이다. 잘못된 값은 400, 없는 게임은 404다.
- 각 항목은 `gameId`, `gameName`, `source`, `state`, `firstFailedAt`, `lastFailedAt`, `failureCount`, `recoveredAt`을 담는다. 실패 시각은 실패한 시도의 시작 시각이고 복구 시각은 다음 성공의 완료 시각이다. 모두 UTC다.
- 미복구 상태는 `recoveredAt`이 null이다. 이력 기능 도입 전에 여러 번 연속 실패한 경우 첫 시각을 알 수 없어 `firstFailedAt`도 null일 수 있다. 지연이나 미설정만으로는 이력이 생성되지 않는다.

## 이벤트 마감 알림 미리보기

`GET /api/notifications/deadlines?hours=24`는 조회 시점부터 30일 이내에 끝나는 관심 게임 일정을 마감순으로 보여 준다. 취소된 일정과 종료 시각 미확정 일정은 제외한다. `hours`는 1~168 사이의 정수이며 범위를 벗어나면 400이다. 생략하면 서버 설정을 사용한다. 조회로 설정이나 발송 기록이 바뀌지 않는다.

- `asOf`는 판단 시각(UTC), `configuredHours`는 서버 설정, `hours`는 이번 조회 기준이다.
- `enabled`는 마감 자동 발송 활성 여부다. 꺼져 있어도 조건을 만족하는 `eligibleCount`를 보여 준다. Discord 자체가 꺼져 있으면 대상별 기존 발송 기록과 요청 제한을 대조할 수 없다.
- `items`의 각 항목은 일정 `event`, 한국 시간으로 종료 시각을 표시한 문구 `message`, 발송 대상 여부 `eligible`, 판단 사유 `reason`을 제공한다. 실제 발송 시점에 조건을 다시 검사한다.

## Discord 발송 결과

`GET /api/notifications/deliveries?status=RETRY&page=0&size=20`은 재시도 대기 건을 최근 예약순으로 조회한다. 게임 번호를 생략하면 모든 게임의 이력이 대상이다. 페이지 번호는 0부터 1,000,000까지이고 크기는 1~100이며 기본 20건이다.

```json
{
  "items": [{
    "gameId": 2, "gameName": "Dota 2", "title": "Update", "sourceUrl": "https://example.org/update",
    "status": "RETRY", "attempts": 1, "collectedAt": "2026-01-01T00:10:00Z",
    "attemptedAt": "2026-01-01T00:10:05Z", "sentAt": null, "nextAttemptAt": "2026-01-01T00:10:35Z",
    "deadlineAt": null,
    "issue": {
      "reason": "Discord 서버 오류",
      "action": "다음 시도 예정 시각이 지나도 발송되지 않으면 대기열 진단을 확인하세요."
    }
  }],
  "page": 0, "hasNext": false
}
```

| 상태 | 의미 |
| --- | --- |
| `PENDING` / `SENDING` | 발송 대기 / 발송 중 |
| `SENT` | 발송 완료 |
| `RETRY` / `FAILED` | 다음 시도가 예약된 실패 / 최종 실패 |
| `UNKNOWN` | 결과 불명. 자동 재발송하지 않는다. |
| `CANCELLED` | 관심 해제 등으로 대기 예약 취소 |

`issue`는 [발송 결과 화면](http://127.0.0.1:8080/settings/notifications/history)과 같은 한국어 안내다. `reason`은 마지막 시도에서 확인한 문제이고 `action`은 권장 조치다. 프로그램에서 재시도 여부를 판단할 때는 `status`와 `nextAttemptAt`을 사용한다.

- `RETRY`는 예정 시각 이후 확인할 곳을, `FAILED`는 웹훅·채널 권한·네트워크 등 원인에 맞는 점검 방법을 안내한다. 알 수 없는 오류는 ‘원인 미확인’으로 표시한다.
- `UNKNOWN`은 실제 수신했을 수 있어 채널에서 직접 확인하도록 안내한다. 조회는 재전송을 일으키지 않는다.
- 그 외 상태는 이전 오류가 남아 있어도 `issue`가 null이다.

공지와 일정의 현재 제목과 링크를 반환한다. 마감 알림은 `deadlineAt`에 예약 당시 종료 시각을, `collectedAt`에 최초 예약 시각을 담는다. 일반 공지의 `deadlineAt`은 null이다. 개별 시도별 로그는 제공하지 않는다. Webhook 주소와 대상 키, 내부 오류 문자열은 응답에 포함하지 않는다.

## 오류

잘못된 입력은 400, 없는 게임이나 경로는 404, 지원하지 않는 메서드는 405(`Allow` 헤더 포함), DB 연결 실패나 쿼리 시간 초과는 503으로 응답한다. 요청 검증과 경로 오류, DB 연결 장애는 아래 형식을 사용한다. 다른 출처에서 관심 목록을 변경하는 브라우저 요청은 CORS 처리 단계에서 403으로 거절될 수 있다.

```json
{"status":404,"message":"등록된 게임을 찾을 수 없습니다."}
```

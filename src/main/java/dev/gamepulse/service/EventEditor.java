package dev.gamepulse.service;

import dev.gamepulse.domain.GameEvent;
import dev.gamepulse.dto.EventForm;
import dev.gamepulse.dto.GameView;
import dev.gamepulse.repository.EventRepository;
import dev.gamepulse.repository.GameRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.UUID;

@Service
public class EventEditor {
    public static class Missing extends RuntimeException {}
    public static class Conflict extends RuntimeException {}
    public static class Invalid extends RuntimeException {
        public Invalid(String message) { super(message); }
    }

    private final GameRepository games;
    private final EventRepository events;

    public EventEditor(GameRepository games, EventRepository events) {
        this.games = games;
        this.events = events;
    }

    public GameEvent get(long gameId, String key) {
        return events.find(gameId, key).orElseThrow(Missing::new);
    }

    @Transactional
    public GameEvent save(long gameId, String key, long revision, EventForm form) {
        // Lock before reading so two simultaneous submissions cannot both pass the duplicate check.
        games.lockById(gameId).orElseThrow(GameNotFoundException::new);
        var game = games.findGameById(gameId).orElseThrow(GameNotFoundException::new);
        GameEvent previous = key == null ? null : get(gameId, key);
        if (previous != null && previous.revision() != revision) throw new Conflict();
        var event = validate(game, previous, form);
        if (events.duplicate(event)) throw new Invalid("같은 게임에 제목과 시작이 같은 일정이 있습니다. 기존 일정을 확인해 주세요.");
        if (previous == null) events.insert(event);
        else if (!events.update(event)) throw new Conflict();
        return event;
    }

    @Transactional
    public GameEvent changeCancellation(long gameId, String key, long revision, boolean cancelled) {
        if (!events.changeCancellation(gameId, key, revision, cancelled)) {
            get(gameId, key);
            throw new Conflict();
        }
        return get(gameId, key);
    }

    private static GameEvent validate(GameView game, GameEvent previous, EventForm form) {
        String url = form.sourceUrl().strip();
        if (!officialLink(game, url)) {
            throw new Invalid("선택한 게임의 공식 공지 상세 주소를 입력하세요. 주소에서 물음표와 그 뒤의 추적 정보는 빼 주세요.");
        }
        if (!validDate(form.noticeDate()) || !validDate(form.startDate())
                || (form.endDate() != null && !validDate(form.endDate()))) {
            throw new Invalid("1900년부터 9998년 사이의 날짜를 입력하세요.");
        }
        ZoneOffset offset;
        try {
            if (!form.offset().matches("[+-]\\d{2}:\\d{2}")) throw new DateTimeException("offset");
            offset = ZoneOffset.of(form.offset());
            if (offset.getTotalSeconds() < -12 * 3600 || offset.getTotalSeconds() > 14 * 3600) {
                throw new DateTimeException("offset");
            }
        } catch (DateTimeException ex) {
            throw new Invalid("서버 시간대는 -12:00부터 +14:00까지 입력하세요. 예시 +08:00");
        }
        String note = form.endNote() == null || form.endNote().isBlank() ? null : form.endNote().strip();
        if ((form.endDate() == null) != (form.endTime() == null) || (form.endDate() == null) == (note == null)) {
            throw new Invalid("종료 날짜와 시각을 함께 입력하거나 종료 조건만 입력하세요.");
        }
        var start = form.startTime() == null ? null : form.startDate().atTime(form.startTime()).toInstant(offset);
        var end = form.endDate() == null ? null : form.endDate().atTime(form.endTime()).toInstant(offset);
        var earliest = start == null ? form.startDate().atStartOfDay().toInstant(offset) : start;
        if (end != null && !end.isAfter(earliest)) throw new Invalid("종료 시각은 시작보다 늦어야 합니다.");
        var event = new GameEvent(game.id(), game.name(), previous == null ? UUID.randomUUID().toString() : previous.eventKey(),
                form.title().strip().replaceAll("\\s+", " "), url, form.noticeDate(), offset, start,
                start == null ? form.startDate() : null, end, note, previous != null && previous.cancelled(),
                previous == null ? 0 : previous.revision());
        if (!validDate(event.firstDay()) || !validDate(event.lastDay()) || event.lastDay().isBefore(event.firstDay())) {
            throw new Invalid("1900년부터 9998년 사이의 날짜와 기간을 확인하세요.");
        }
        return event;
    }

    private static boolean validDate(LocalDate date) {
        return date.getYear() >= 1900 && date.getYear() <= 9998;
    }

    private static boolean officialLink(GameView game, String url) {
        if (game.steamAppId() != null) {
            return url.matches("https://store\\.steampowered\\.com/news/app/" + game.steamAppId() + "/view/[0-9]+/?")
                    || url.matches("https://steamcommunity\\.com/games/" + game.steamAppId() + "/announcements/detail/[0-9]+/?");
        }
        String base = game.officialNewsUrl();
        if (base == null || !url.startsWith(base + "/")) return false;
        String path = url.substring(base.length() + 1);
        return path.matches("(?:detail/)?[0-9]+/?");
    }
}

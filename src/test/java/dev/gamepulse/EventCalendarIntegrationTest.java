package dev.gamepulse;

import dev.gamepulse.service.EventCalendarService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.stream.Collectors;

import static dev.gamepulse.domain.EventState.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:calendar;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "gamepulse.steam.enabled=false", "gamepulse.discord.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class EventCalendarIntegrationTest {
    @Autowired EventCalendarService events;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @MockitoBean Clock clock;
    private long endfield;

    @BeforeEach
    void atDecember() {
        endfield = db.queryForObject("SELECT id FROM games WHERE app_store_id=6752642477", Long.class);
        when(clock.instant()).thenReturn(Instant.parse("2026-12-30T10:00:00Z"));
    }

    private MockHttpServletRequestBuilder schedule(String path) {
        return post(path).param("title", "달력 테스트").param("noticeDate", "2026-12-29")
                .param("sourceUrl", "https://endfield.gryphline.com/ko-kr/news/0740")
                .param("startDate", "2027-01-31").param("offset", "+08:00");
    }

    @Test
    void createsInServerTimeAndRejectsDuplicatesAndWrongOrigins() throws Exception {
        mvc.perform(get("/events/new")).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"startTime\"")));
        var request = schedule("/events/new").param("gameId", Long.toString(endfield))
                .param("startTime", "23:30").param("endDate", "2027-02-01").param("endTime", "11:00");
        mvc.perform(request.header("Origin", "http://localhost")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/events?month=2027-02&gameId=" + endfield));
        mvc.perform(get("/api/events?month=2027-02"))
                .andExpect(jsonPath("$[0].startsAt").value("2027-01-31T15:30:00Z"))
                .andExpect(jsonPath("$[0].endsAt").value("2027-02-01T03:00:00Z"));
        mvc.perform(request).andExpect(status().isBadRequest()).andExpect(content().string(containsString("기존 일정")));
        mvc.perform(post("/events/new").header("Origin", "https://example.org")).andExpect(status().isForbidden());
        assertThat(events.calendar("2027-02", null, null, null).events()).hasSize(1);
    }

    @Test
    void editsCancelsAndRestoresWithoutRecreatingRowsOrDeliveries() throws Exception {
        String path = "/events/" + endfield + "/supply-2";
        mvc.perform(get(path + "/edit")).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"2026-12-31\"")))
                .andExpect(content().string(containsString("value=\"04:00")))
                .andExpect(content().string(containsString("value=\"+08:00\"")));
        mvc.perform(schedule(path + "/edit").param("revision", "0").param("endNote", "점검 전"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(schedule(path + "/edit").param("revision", "0").param("endNote", "이전 화면"))
                .andExpect(status().isConflict());
        mvc.perform(post(path + "/cancel").param("revision", "0")).andExpect(status().isConflict());
        mvc.perform(post(path + "/cancel").param("revision", "1").header("Origin", "https://example.org"))
                .andExpect(status().isForbidden());
        mvc.perform(post(path + "/cancel").param("revision", "1")).andExpect(status().is3xxRedirection());
        mvc.perform(get(path + "/edit")).andExpect(content().string(containsString("일정 복구 확인")));
        assertThat(events.calendar("2027-01", 31, null, CANCELLED).events()).hasSize(1);
        mvc.perform(post(path + "/restore").param("revision", "2")).andExpect(status().is3xxRedirection());
        var restored = events.calendar("2027-01", 31, null, UPCOMING).events().getFirst().event();
        assertThat(restored.eventKey()).isEqualTo("supply-2");
        assertThat(restored.endNote()).isEqualTo("점검 전");
        assertThat(restored.startsAt()).isNull();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM game_events", Integer.class)).isEqualTo(8);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM news_items", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isZero();
    }

    @Test
    void matchesSteamAppAndRoundTripsZeroOffsetAndDateOnlyStart() throws Exception {
        long steam = db.queryForObject("SELECT id FROM games WHERE steam_app_id=730", Long.class);
        for (long app : new long[]{570, 730}) {
            var request = post("/events/new").param("gameId", Long.toString(steam))
                    .param("title", "테스트 <이벤트>").param("noticeDate", "2027-01-11")
                    .param("sourceUrl", "https://store.steampowered.com/news/app/" + app + "/view/1234")
                    .param("offset", "+00:00").param("startDate", "2027-01-20").param("startTime", "")
                    .param("endDate", "").param("endTime", "").param("endNote", "업데이트 전");
            mvc.perform(request).andExpect(app == 730 ? status().is3xxRedirection() : status().isBadRequest());
        }
        var saved = events.calendar("2027-01", 20, steam, null).events().getFirst().event();
        mvc.perform(get("/events/{game}/{key}/edit", steam, saved.eventKey()))
                .andExpect(content().string(containsString("value=\"+00:00\"")))
                .andExpect(content().string(containsString("테스트 &lt;이벤트&gt;")));
    }

    @Test
    void validatesSourceRangeDatesOffsetAndExclusiveEndFields() throws Exception {
        String path = "/events/" + endfield + "/gift-sorting/edit";
        var valid = schedule(path).param("revision", "0").param("endNote", "업데이트 전");
        for (var invalid : new String[][]{
                {"sourceUrl", "https://endfield.gryphline.com.evil.example/ko-kr/news/1234"},
                {"sourceUrl", "javascript:alert(1)"}, {"sourceUrl", "https://endfield.gryphline.com/ko-kr/news/../12"},
                {"startDate", "2027-02-29"}, {"offset", "+15:00"}, {"title", " "}, {"endNote", ""},
                {"endDate", "2027-02-01"}}) {
            var request = post(path).param(invalid[0], invalid[1]);
            request.merge(valid);
            mvc.perform(request).andExpect(status().isBadRequest());
        }
        mvc.perform(schedule(path).param("revision", "0").param("startTime", "12:00")
                .param("endDate", "2027-01-31").param("endTime", "12:00")).andExpect(status().isBadRequest());
        mvc.perform(schedule(path).param("revision", "0").param("endNote", "조건")
                .param("endDate", "2027-02-01").param("endTime", "11:00")).andExpect(status().isBadRequest());
        mvc.perform(get("/events/999/missing/edit")).andExpect(status().isNotFound());
        mvc.perform(valid).andExpect(status().is3xxRedirection());
    }

    @Test
    void distinguishesNoticeDateAndIntervalsAndKeepsUnknownEndsOutOfActiveCount() throws Exception {
        var calendar = events.calendar(null, null, null, null);
        var entries = calendar.events().stream().collect(Collectors.toMap(e -> e.event().eventKey(), e -> e));
        assertThat(entries).hasSize(8);
        assertThat(entries.get("supply-1").state()).isEqualTo(ENDED);
        assertThat(entries.get("supply-2").state()).isEqualTo(UPCOMING);
        assertThat(entries.get("gift-sorting").state()).isEqualTo(UNCERTAIN);
        assertThat(entries.get("gift-sorting").event().startLabel()).isEqualTo("2026.12.23 13:00");
        assertThat(events.calendar("2026-11", null, null, null).events()).isEmpty();
        mvc.perform(get("/api/events?state=ONGOING"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].noticeDate").value("2026-12-29"))
                .andExpect(jsonPath("$[0].startsAt").doesNotExist())
                .andExpect(jsonPath("$[0].startsOn").value("2026-12-29"))
                .andExpect(jsonPath("$[0].endsAt").value("2027-01-06T20:00:00Z"));
        when(clock.instant()).thenReturn(Instant.parse("2026-12-29T15:30:00Z"));
        assertThat(events.calendar(null, null, null, ONGOING).events()).isEmpty();
    }

    @Test
    void carriesOverNewYearAndUsesExclusiveEndAndKoreanMidnight() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-30T20:00:00Z"));
        assertThat(events.calendar(null, 31, null, ONGOING).events()).hasSize(2);
        when(clock.instant()).thenReturn(Instant.parse("2026-12-31T15:00:00Z"));
        var january = events.calendar(null, 1, null, ONGOING);
        assertThat(january.month().toString()).isEqualTo("2027-01");
        assertThat(january.events()).hasSize(2);
        assertThat(january.days().getFirst().today()).isTrue();
        when(clock.instant()).thenReturn(Instant.parse("2027-01-06T20:00:00Z"));
        assertThat(events.calendar(null, 7, null, ENDED).events()).hasSize(2);
        assertThat(events.calendar(null, 8, null, null).events()).isEmpty();
        db.update("UPDATE game_events SET ends_at='2026-12-31 15:00:00' WHERE event_key='supply-2'");
        assertThat(events.calendar(null, null, null, null).events()).hasSize(1);
    }

    @Test
    void cancellationAndScheduleChangesUseSameRowWithoutCreatingNewsOrDeliveries() {
        db.update("UPDATE game_events SET cancelled=true WHERE event_key='supply-2'");
        assertThat(events.calendar(null, 31, null, CANCELLED).events()).hasSize(1);
        assertThat(events.calendar(null, 31, null, UPCOMING).events()).isEmpty();
        db.update("UPDATE game_events SET ends_at='2027-01-06 20:00:00',end_note=NULL WHERE event_key='gift-sorting'");
        assertThat(events.calendar(null, 30, null, ONGOING).events()).hasSize(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM news_items", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_deliveries", Integer.class)).isZero();
    }

    @Test
    void validatesFiltersAndRendersMonthAndGameNavigation() throws Exception {
        mvc.perform(get("/events")).andExpect(status().isOk())
                .andExpect(content().string(containsString("2026.12.31 05:00")))
                .andExpect(content().string(containsString("버전 업데이트 점검 전")))
                .andExpect(content().string(containsString("https://endfield.gryphline.com/ko-kr/news/0740")));
        mvc.perform(get("/events?month=2027-01&day=1")).andExpect(status().isOk())
                .andExpect(content().string(containsString("이성 보급 · 2차")));
        long steam = db.queryForObject("SELECT id FROM games WHERE steam_app_id=730", Long.class);
        mvc.perform(get("/api/events").param("gameId", Long.toString(steam)))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/events?gameId=99999")).andExpect(status().isNotFound());
        for (String query : new String[]{"month=2027-02&day=29", "month=2027-13", "day=0", "gameId=-1", "state=XYZ"}) {
            mvc.perform(get("/api/events?" + query)).andExpect(status().isBadRequest());
        }
    }
}

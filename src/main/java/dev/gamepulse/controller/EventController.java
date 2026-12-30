package dev.gamepulse.controller;

import dev.gamepulse.domain.EventState;
import dev.gamepulse.service.EventCalendarService;
import dev.gamepulse.service.FeedService;
import jakarta.validation.constraints.Positive;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
public class EventController {
    private final EventCalendarService events;
    private final FeedService feed;

    public EventController(EventCalendarService events, FeedService feed) {
        this.events = events;
        this.feed = feed;
    }

    @GetMapping("/events")
    public String page(@RequestParam(required = false) String month, @RequestParam(required = false) Integer day,
                       @RequestParam(required = false) @Positive Long gameId,
                       @RequestParam(required = false) EventState state, Model model) {
        var calendar = events.calendar(month, day, gameId, state);
        model.addAttribute("calendar", calendar);
        model.addAttribute("month", calendar.month());
        model.addAttribute("games", feed.games());
        model.addAttribute("gameId", gameId);
        model.addAttribute("state", state);
        model.addAttribute("states", EventState.values());
        return "events";
    }

    @GetMapping("/api/events")
    @ResponseBody
    public List<EventCalendarService.Entry> events(@RequestParam(required = false) String month,
            @RequestParam(required = false) Integer day, @RequestParam(required = false) @Positive Long gameId,
            @RequestParam(required = false) EventState state) {
        return events.calendar(month, day, gameId, state).events();
    }
}

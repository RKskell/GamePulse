package dev.gamepulse.controller;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.dto.NewsView;
import dev.gamepulse.service.FeedService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class FeedApiController {
    private final FeedService feed;

    public FeedApiController(FeedService feed) {
        this.feed = feed;
    }

    @GetMapping("/games")
    public List<GameView> games() {
        return feed.games();
    }

    @GetMapping("/news")
    public List<NewsView> news(@RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return feed.latest(page, size);
    }
}

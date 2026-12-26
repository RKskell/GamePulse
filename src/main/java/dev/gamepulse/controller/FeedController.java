package dev.gamepulse.controller;

import dev.gamepulse.service.FeedService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class FeedController {
    private final FeedService feed;

    public FeedController(FeedService feed) {
        this.feed = feed;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("news", feed.latest(0, 20));
        return "feed";
    }
}

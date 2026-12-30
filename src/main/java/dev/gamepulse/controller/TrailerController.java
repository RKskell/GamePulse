package dev.gamepulse.controller;

import dev.gamepulse.dto.Trailer;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.TrailerService;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
public class TrailerController {
    private final TrailerService trailers;
    private final FeedService feed;

    public TrailerController(TrailerService trailers, FeedService feed) {
        this.trailers = trailers;
        this.feed = feed;
    }

    @GetMapping("/trailers")
    public String gallery(@RequestParam(required = false) @Positive Long gameId,
                          @RequestParam(defaultValue = "") @Size(max = 100) String q,
                          @RequestParam(defaultValue = "false") boolean favoritesOnly, Model model) {
        model.addAttribute("trailers", trailers.search(gameId, q, favoritesOnly));
        model.addAttribute("channels", trailers.channelIds());
        model.addAttribute("games", feed.games());
        model.addAttribute("gameId", gameId);
        model.addAttribute("q", q.strip());
        model.addAttribute("favoritesOnly", favoritesOnly);
        return "trailers";
    }

    @GetMapping("/api/trailers")
    @ResponseBody
    public List<Trailer> videos(@RequestParam(required = false) @Positive Long gameId,
                                @RequestParam(defaultValue = "") @Size(max = 100) String q,
                                @RequestParam(defaultValue = "false") boolean favoritesOnly) {
        return trailers.search(gameId, q, favoritesOnly);
    }
}

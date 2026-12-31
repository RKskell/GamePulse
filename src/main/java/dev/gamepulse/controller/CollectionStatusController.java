package dev.gamepulse.controller;

import dev.gamepulse.domain.CollectionSource;
import dev.gamepulse.dto.CollectionIncident;
import dev.gamepulse.dto.CollectionView;
import dev.gamepulse.service.CollectionStatusService;
import dev.gamepulse.service.CollectionStatusService.Filter;
import dev.gamepulse.service.FeedService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
public class CollectionStatusController {
    private final CollectionStatusService status;
    private final FeedService feed;

    public CollectionStatusController(CollectionStatusService status, FeedService feed) {
        this.status = status;
        this.feed = feed;
    }

    @GetMapping("/collections")
    public String page(@RequestParam(defaultValue = "ALL") Filter state, Model model) {
        var allRows = status.list();
        model.addAttribute("allRows", allRows);
        model.addAttribute("filters", Filter.values());
        model.addAttribute("selected", state);
        model.addAttribute("rows", state.select(allRows));
        return "collections";
    }

    @GetMapping("/collections/history")
    public String history(@RequestParam(required = false) @Positive Long gameId,
                          @RequestParam(required = false) CollectionSource source,
                          @RequestParam(required = false) CollectionIncident.State state,
                          @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page, Model model) {
        model.addAttribute("games", feed.games());
        model.addAttribute("sources", CollectionSource.values());
        model.addAttribute("gameId", gameId);
        model.addAttribute("source", source);
        model.addAttribute("state", state);
        model.addAttribute("history", status.history(gameId, source, state, page, 20));
        return "collection-history";
    }

    @ResponseBody
    @GetMapping("/api/collections/history")
    public CollectionStatusService.History incidents(@RequestParam(required = false) @Positive Long gameId,
                                                     @RequestParam(required = false) CollectionSource source,
                                                     @RequestParam(required = false) CollectionIncident.State state,
                                                     @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return status.history(gameId, source, state, page, size);
    }

    @GetMapping("/api/collections")
    @ResponseBody
    public List<CollectionView> collections(@RequestParam(defaultValue = "ALL") Filter state) {
        return state.select(status.list());
    }
}

package dev.gamepulse.controller;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.dto.GameView;
import dev.gamepulse.dto.NewsSearch;
import dev.gamepulse.external.EndfieldFeed;
import dev.gamepulse.service.AppStoreHistoryService;
import dev.gamepulse.service.EndfieldNoticeService;
import dev.gamepulse.service.FavoriteService;
import dev.gamepulse.service.FeedService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class FeedController {
    private static final int PAGE_SIZE = 20;
    private final FeedService feed;
    private final FavoriteService favorites;
    private final EndfieldNoticeService notices;
    private final AppStoreHistoryService versions;

    public FeedController(FeedService feed, FavoriteService favorites, EndfieldNoticeService notices,
                          AppStoreHistoryService versions) {
        this.feed = feed;
        this.favorites = favorites;
        this.notices = notices;
        this.versions = versions;
    }

    @GetMapping("/")
    public String home(@RequestParam(required = false) @Positive Long gameId,
                       @Valid @ModelAttribute("filters") NewsSearch filters, Model model) {
        model.addAttribute("games", feed.games());
        model.addAttribute("gameId", gameId);
        model.addAttribute("news", feed.search(gameId, filters, false, PAGE_SIZE, null));
        return render(model, "home", "최신 게임 공지", "/", filters.q());
    }

    @GetMapping("/games")
    public String games(@RequestParam(defaultValue = "") @Size(max = 100) String q, Model model) {
        model.addAttribute("games", feed.games(q));
        model.addAttribute("favoriteIds", favorites.games().stream().map(GameView::id).toList());
        return render(model, "games", "게임 목록", "/games", q);
    }

    @GetMapping("/games/{id}")
    public String detail(@PathVariable @Positive long id,
                         @RequestParam(required = false) NewsCategory officialTopic,
                         @Valid @ModelAttribute("filters") NewsSearch filters, Model model) {
        var game = feed.game(id);
        model.addAttribute("game", game);
        if (game.appStoreId() != null) model.addAttribute("iosHistory", versions.history(game));
        model.addAttribute("favorite", favorites.contains(id));
        boolean endfield = EndfieldFeed.HOME.equals(game.officialNewsUrl());
        model.addAttribute("endfield", endfield);
        if (endfield) model.addAttribute("noticeStatus", notices.status());
        model.addAttribute("officialTopic", endfield ? officialTopic : null);
        model.addAttribute("news", feed.search(id, filters, false, PAGE_SIZE, endfield ? officialTopic : null));
        return render(model, "detail", game.name(), "/games/" + id, filters.q());
    }

    @GetMapping("/favorites")
    public String favorites(@Valid @ModelAttribute("filters") NewsSearch filters, Model model) {
        model.addAttribute("games", favorites.games());
        model.addAttribute("news", feed.search(null, filters, true, PAGE_SIZE, null));
        return render(model, "favorites", "관심 게임", "/favorites", filters.q());
    }

    @PostMapping("/games/{id}/favorite")
    public String favorite(@PathVariable @Positive long id, @RequestParam boolean enabled,
                           @RequestParam(defaultValue = "detail") String from,
                           @Valid @ModelAttribute NewsSearch filters,
                           @RequestParam(required = false) NewsCategory officialTopic,
                           RedirectAttributes redirect) {
        favorites.setFavorite(id, enabled);
        if (!filters.q().isBlank()) redirect.addAttribute("q", filters.q());
        if (filters.sourceCheck() != null) redirect.addAttribute("sourceCheck", filters.sourceCheck());
        if (filters.checkedThrough() != null) redirect.addAttribute("checkedThrough", filters.checkedThrough().toString());
        if (officialTopic != null) redirect.addAttribute("officialTopic", officialTopic);
        return switch (from) {
            case "games" -> "redirect:/games";
            case "favorites" -> "redirect:/favorites";
            default -> "redirect:/games/" + id;
        };
    }

    private String render(Model model, String section, String title, String path, String q) {
        model.addAttribute("section", section);
        model.addAttribute("title", title);
        model.addAttribute("path", path);
        model.addAttribute("q", q.strip());
        return "feed";
    }
}

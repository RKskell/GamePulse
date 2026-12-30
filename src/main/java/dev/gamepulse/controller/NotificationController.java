package dev.gamepulse.controller;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.dto.DeliveryView;
import dev.gamepulse.dto.GameView;
import dev.gamepulse.service.DeliveryHistoryService;
import dev.gamepulse.service.DeadlineService;
import dev.gamepulse.service.FavoriteService;
import dev.gamepulse.service.FeedService;
import dev.gamepulse.service.NotificationPreferences;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Set;
import java.util.stream.Collectors;

@Controller
public class NotificationController {
    public enum Action { SAVE, RESET }

    private final FeedService feed;
    private final FavoriteService favorites;
    private final NotificationPreferences preferences;
    private final DeliveryHistoryService deliveries;
    private final DeadlineService deadlines;
    private final boolean enabled;

    public NotificationController(FeedService feed, FavoriteService favorites, NotificationPreferences preferences,
                                  DeliveryHistoryService deliveries, DeadlineService deadlines,
                                  @Value("${gamepulse.discord.enabled}") boolean enabled) {
        this.deadlines = deadlines;
        this.feed = feed;
        this.favorites = favorites;
        this.preferences = preferences;
        this.deliveries = deliveries;
        this.enabled = enabled;
    }

    @GetMapping("/settings/notifications")
    public String settings(@RequestParam(required = false) @Positive Long gameId, Model model) {
        var games = feed.games();
        var saved = favorites.games();
        model.addAttribute("games", games);
        model.addAttribute("enabled", enabled);
        if (games.isEmpty() && gameId == null) return "notifications";

        var game = gameId == null ? (saved.isEmpty() ? games : saved).getFirst() : feed.game(gameId);
        var favoriteIds = saved.stream().map(GameView::id).collect(Collectors.toSet());
        var selection = preferences.selection(game.id());
        var recent = feed.search(game.id(), "", false, 0, 20).getContent();
        var examples = preferences.preview(selection, recent);
        model.addAttribute("game", game);
        model.addAttribute("favoriteIds", favoriteIds);
        model.addAttribute("selection", selection);
        model.addAttribute("defaults", preferences.defaultLabels());
        model.addAttribute("topics", NewsCategory.values());
        model.addAttribute("examples", examples);
        model.addAttribute("matching", examples.stream().filter(NotificationPreferences.Example::matches).count());
        return "notifications";
    }

    @PostMapping("/settings/notifications/{gameId}")
    public String update(@PathVariable @Positive long gameId, @RequestParam Action action,
                         @RequestParam(required = false) @Size(max = 5) Set<@NotNull NewsCategory> categories,
                         RedirectAttributes redirect) {
        if (action == Action.RESET) {
            preferences.reset(gameId);
            redirect.addFlashAttribute("notice", "기본 분류로 복원했습니다.");
        } else {
            var selected = categories == null ? Set.<NewsCategory>of() : categories;
            preferences.save(gameId, selected);
            redirect.addFlashAttribute("notice", selected.isEmpty() ? "이 게임의 새 알림을 껐습니다." : "알림 분류를 저장했습니다.");
        }
        redirect.addAttribute("gameId", gameId);
        return "redirect:/settings/notifications";
    }

    @GetMapping("/settings/notifications/deadlines")
    public String deadlines(@RequestParam(required = false) @Min(1) @Max(168) Integer hours, Model model) {
        model.addAttribute("preview", deadlines.preview(hours));
        return "deadlines";
    }

    @GetMapping("/api/notifications/deadlines")
    @ResponseBody
    public DeadlineService.Preview preview(@RequestParam(required = false) @Min(1) @Max(168) Integer hours) {
        return deadlines.preview(hours);
    }

    @GetMapping("/settings/notifications/history")
    public String history(@RequestParam(required = false) @Positive Long gameId,
                          @RequestParam(required = false) DeliveryView.Status status,
                          @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page, Model model) {
        model.addAttribute("games", feed.games());
        model.addAttribute("gameId", gameId);
        model.addAttribute("statuses", DeliveryView.Status.values());
        model.addAttribute("status", status);
        model.addAttribute("history", deliveries.history(gameId, status, page, 20));
        return "delivery-history";
    }

    @GetMapping("/api/notifications/deliveries")
    @ResponseBody
    public DeliveryHistoryService.History results(@RequestParam(required = false) @Positive Long gameId,
                                                  @RequestParam(required = false) DeliveryView.Status status,
                                                  @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return deliveries.history(gameId, status, page, size);
    }
}

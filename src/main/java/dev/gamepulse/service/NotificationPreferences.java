package dev.gamepulse.service;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.dto.NewsView;
import dev.gamepulse.repository.GameRepository;
import dev.gamepulse.repository.NotificationPreferenceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class NotificationPreferences {
    public record Selection(boolean inherited, Set<NewsCategory> categories) {
        public boolean matches(List<NewsCategory> topics) {
            return topics.stream().anyMatch(categories::contains);
        }
    }

    public record Example(String title, String sourceUrl, String topics, boolean matches) {}

    private final NotificationPreferenceRepository preferences;
    private final GameRepository games;
    private final Set<NewsCategory> defaults;

    public NotificationPreferences(NotificationPreferenceRepository preferences, GameRepository games,
                                   @Value("${gamepulse.discord.categories}") Set<NewsCategory> defaults) {
        this.preferences = preferences;
        this.games = games;
        this.defaults = Set.copyOf(defaults);
    }

    public Selection selection(long gameId) {
        var custom = preferences.find(gameId);
        return new Selection(custom.isEmpty(), custom.orElse(defaults));
    }

    public boolean allowsEvent(String categories) {
        if (categories == null) return defaults.contains(NewsCategory.EVENT);
        return !categories.isEmpty() && NewsCategory.decode(categories).contains(NewsCategory.EVENT);
    }

    public String defaultLabels() {
        if (defaults.isEmpty()) return "새 알림 끄기";
        return defaults.stream().sorted().map(NewsCategory::label).collect(Collectors.joining(" · "));
    }

    public List<Example> preview(Selection selection, List<NewsView> recent) {
        return recent.stream().map(item -> new Example(
                NewsCategory.notificationTitle(item.officialTopics(), item.title()), item.sourceUrl(),
                item.categories().stream().map(Enum::name).collect(Collectors.joining(",")),
                selection.matches(item.categories()))).toList();
    }

    @Transactional
    public void save(long gameId, Set<NewsCategory> categories) {
        games.lockById(gameId).orElseThrow(GameNotFoundException::new);
        preferences.save(gameId, categories);
    }

    @Transactional
    public void reset(long gameId) {
        games.lockById(gameId).orElseThrow(GameNotFoundException::new);
        preferences.reset(gameId);
    }
}

package dev.gamepulse.service;

import dev.gamepulse.dto.GameView;
import dev.gamepulse.dto.NewsView;
import dev.gamepulse.repository.GameRepository;
import dev.gamepulse.repository.NewsRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class FeedService {
    private final GameRepository games;
    private final NewsRepository news;

    public FeedService(GameRepository games, NewsRepository news) {
        this.games = games;
        this.news = news;
    }

    public List<GameView> games() {
        return games.findAllByOrderByNameAsc();
    }

    public List<NewsView> latest(int page, int size) {
        return news.latest(PageRequest.of(page, size));
    }
}

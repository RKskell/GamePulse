package dev.gamepulse.service;

import dev.gamepulse.dto.DeliveryView;
import dev.gamepulse.repository.DeliveryRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DeliveryHistoryService {
    public record History(List<DeliveryView> items, int page, boolean hasNext) {}

    private final DeliveryRepository deliveries;
    private final FeedService feed;

    public DeliveryHistoryService(DeliveryRepository deliveries, FeedService feed) {
        this.deliveries = deliveries;
        this.feed = feed;
    }

    public History history(Long gameId, DeliveryView.Status status, int page, int size) {
        if (gameId != null) feed.game(gameId);
        var rows = deliveries.history(gameId, status, size + 1, page * size);
        boolean hasNext = rows.size() > size;
        return new History(hasNext ? rows.subList(0, size) : rows, page, hasNext);
    }
}

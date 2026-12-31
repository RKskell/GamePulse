package dev.gamepulse.repository;

import dev.gamepulse.domain.NewsItem;
import dev.gamepulse.domain.SourceCheck;
import dev.gamepulse.dto.NewsView;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface NewsRepository extends Repository<NewsItem, Long> {

    interface ObservedRelease {
        String getExternalId();
        Instant getPublishedAt();
        Instant getCollectedAt();
    }

    // Use the same Instant mapping as the news feed for both H2 and MySQL.
    @Query("""
            select n.externalId as externalId, n.publishedAt as publishedAt, n.collectedAt as collectedAt
            from NewsItem n where n.game.id = ?1 and n.source = 'APP_STORE_KR'
            """)
    List<ObservedRelease> appStoreReleases(long gameId);

    @Query("""
            select new dev.gamepulse.dto.NewsView(n.id, g.id, g.name, g.steamAppId, n.source, n.externalId,
                    n.title, n.sourceUrl, n.publishedAt, n.collectedAt, n.officialTopics,
                    n.revisedAt, n.revisionCount, n.previousTitle, n.sourceCheck, n.sourceCheckedAt)
            from NewsItem n join n.game g
            where (:gameId is null or g.id = :gameId)
              and (:officialTopic is null or locate(:officialTopic, n.officialTopics) > 0)
              and (:q = '' or locate(lower(:q), lower(n.title)) > 0)
              and (:uncheckedOnly = false or (n.source in ('STEAM', 'ENDFIELD_KR') and n.sourceCheck is null))
              and (:result is null or n.sourceCheck = :result)
              and (:exclusiveEnd is null or n.sourceCheckedAt < :exclusiveEnd)
              and (:favoritesOnly = false or exists
                   (select f.gameId from FavoriteGame f where f.gameId = g.id))
            order by case when :result is not null or :exclusiveEnd is not null then n.sourceCheckedAt end asc,
                     n.publishedAt desc, n.id desc
            """)
    Slice<NewsView> search(Long gameId, String q, boolean favoritesOnly, String officialTopic,
                           boolean uncheckedOnly, SourceCheck result, Instant exclusiveEnd, Pageable pageable);

    @Query("select n.externalId from NewsItem n where n.game.id = ?1 and n.source = ?2 and n.externalId in ?3")
    List<String> existingIds(long gameId, String source, List<String> ids);

    // Serialize URL changes with checks submitted while a collection batch is running.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from NewsItem n where n.game.id = ?1 and n.source = ?2 and n.externalId in ?3")
    List<NewsItem> existingItems(long gameId, String source, List<String> ids);

    @Modifying
    @Query("""
            update NewsItem n set n.sourceCheck = ?3, n.sourceCheckedAt = ?4
            where n.id = ?1 and n.revisionCount = ?2 and n.source in ('STEAM', 'ENDFIELD_KR')
            """)
    int recordSourceCheck(long id, int revision, SourceCheck check, Instant checkedAt);

    @Query("select max(n.publishedAt) from NewsItem n where n.game.id = ?1 and n.source = ?2")
    Instant lastPublishedAt(long gameId, String source);

    // A concurrent insert of the same announcement must preserve the first collection time.
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO news_items (game_id, source, external_id, title, source_url, published_at, collected_at,
                                    official_topics, alerts_managed)
            VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
            ON DUPLICATE KEY UPDATE id = id
            """, nativeQuery = true)
    void insertNews(long gameId, String source, String externalId, String title, String sourceUrl,
                    Instant publishedAt, Instant collectedAt, String officialTopics, boolean alertsManaged);

    long count();
}

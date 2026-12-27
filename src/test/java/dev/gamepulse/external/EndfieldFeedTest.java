package dev.gamepulse.external;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.dto.Announcement;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static dev.gamepulse.domain.NewsCategory.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EndfieldFeedTest {
    private final EndfieldFeed parser = new EndfieldFeed();

    private List<Announcement> parse(String xml) throws IOException {
        return parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void atomUnwrapsSearchLinksRetainsLeadingZeroAndDoesNotStoreSummary() throws Exception {
        var notices = parse("""
                <feed xmlns="http://www.w3.org/2005/Atom">
                  <entry>
                    <title type="html">버전 &lt;b&gt;업데이트&lt;/b&gt;</title>
                    <link rel="self" href="https://example.org"/>
                    <link rel="alternate" href="https://www.google.com/url?rct=j&amp;url=https%3A%2F%2Fendfield.gryphline.com%2Fko-kr%2Fnews%2F0740%3Fsource%3Da&amp;ct=ga"/>
                    <published>2026-11-25T10:00:00+09:00</published>
                    <content type="html">점검, 신규 오퍼레이터와 이벤트</content>
                  </entry>
                  <entry><title>중복</title><link href="https://endfield.gryphline.com/ko-kr/news/0740/"/>
                    <updated>2026-11-25T01:00:00Z</updated></entry>
                </feed>
                """);
        assertThat(notices).containsExactly(new Announcement("0740", "버전 업데이트",
                EndfieldFeed.HOME + "/0740", Instant.parse("2026-11-25T01:00:00Z"),
                List.of(MAINTENANCE, CHARACTER, EVENT, UPDATE)));
    }

    @Test
    void rssRejectsUnrelatedAndInvalidEntriesButRetainsGoodNotices() throws Exception {
        String entry = """
                <item><title>오퍼레이터 「로시」 소개</title><link>https://endfield.gryphline.com/ko-kr/news/0012</link>
                <pubDate>Thu, 24 Dec 2026 09:00:00 +0900</pubDate><category>EVENT</category></item>
                """;
        var notices = parse("<rss><channel>" + entry + entry.replace(".com/", ".com.example.org/")
                + entry.replace("ko-kr", "en-us") + entry.replace("/0012", "/../123")
                + entry.replace("2026", "bad").replace("0012", "3456") + "</channel></rss>");
        assertThat(notices).hasSize(1);
        assertThat(notices.getFirst().topics()).containsExactly(CHARACTER, EVENT);
        assertThat(notices.getFirst().publishedAt()).isEqualTo(Instant.parse("2026-12-24T00:00:00Z"));
        assertThat(NewsCategory.official("신규 게임 도구와 기존 오퍼레이터", List.of())).containsExactly(NEWS);
        assertThat(NewsCategory.official("오퍼레이터 정보 공개", List.of())).containsExactly(CHARACTER);
    }

    @Test
    void invalidXmlAndIrrelevantResultsAreNotHealthyEmptyFeeds() throws Exception {
        assertThat(parse("<feed/>")).isEmpty();
        for (String xml : List.of("<html/>", "<rss/>", "<feed><entry/></feed>", "<feed>",
                "<!DOCTYPE feed [<!ENTITY x SYSTEM 'file:///not-used'>]><feed>&x;</feed>")) {
            assertThatThrownBy(() -> parse(xml)).isInstanceOf(IOException.class);
        }
    }

    @Test
    void rejectsNonFeedAddressesBeforeNetworking() {
        var client = new EndfieldFeedClient(parser);
        for (String url : List.of(EndfieldFeed.HOME, "https://www.google.com.evil.invalid/alerts/feeds/1/2",
                "http://www.google.com/alerts/feeds/1/2", "https://www.google.com/alerts/feeds/1/2?next=bad")) {
            assertThatThrownBy(() -> client.remote(url)).isInstanceOf(IOException.class);
        }
    }
}

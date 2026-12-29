package dev.gamepulse.external;

import dev.gamepulse.dto.Announcement;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class SteamWebApiClientTest {
    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://api.steampowered.com");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final SteamWebApiClient client = new SteamWebApiClient(builder.build());
    private static final String URL = "https://api.steampowered.com/ISteamNews/GetNewsForApp/v2/"
            + "?appid=730&count=20&maxlength=1&feeds=steam_community_announcements&format=json";

    @Test
    void requestsEarlierAnnouncementsUsingAnExclusiveEpochSecond() {
        server.expect(requestTo(URL.replace("count=20", "count=50") + "&enddate=1700000001"))
                .andRespond(withSuccess("""
                        {"appnews":{"appid":730,"newsitems":[{"gid":"23","title":"Patch",
                         "url":"https://example.org/news","date":1700000000}]}}
                        """, MediaType.APPLICATION_JSON));
        assertThat(client.fetchBefore(730, 1700000001)).extracting(Announcement::externalId).containsExactly("23");
        server.verify();
    }

    @Test
    void fullPageWithInvalidRowsCannotMasqueradeAsTheLastPage() {
        String valid = """
                {"gid":"23","title":"Patch","url":"https://example.org/news","date":1700000000},
                """;
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"appnews":{"appid":730,"newsitems":[%s{}]}}
                """.formatted(valid.repeat(19)), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.fetch(730)).isInstanceOf(RestClientException.class);
    }

    @Test
    void readsMetadataAndSkipsInvalidItems() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"appnews":{"appid":730,"count":4,"newsitems":[
                  {"gid":"18446744073709551615","title":" 패치 ","url":"https://example.org/news",
                   "date":1700000000,"contents":"ignored","feedname":"steam_community_announcements","appid":730},
                  {"gid":"2","title":"bad","url":"javascript:alert(1)","date":1700000000},
                  {"gid":"3","title":"other","url":"https://example.org","date":1700000000,"appid":570},
                  {"gid":"4","title":"  ","url":"https://example.org","date":1700000000}
                ]}}
                """, MediaType.APPLICATION_JSON));

        assertThat(client.fetch(730)).containsExactly(new Announcement(
                "18446744073709551615", "패치", "https://example.org/news", Instant.ofEpochSecond(1700000000)));
        server.verify();
    }

    @Test
    void allInvalidItemsDoNotCountAsAnEmptyInitialFeed() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"appnews":{"appid":730,"newsitems":[{"title":"invalid"}]}}
                """, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.fetch(730)).isInstanceOf(RestClientException.class);
    }

    @Test
    void rejectsMismatchedApp() {
        server.expect(requestTo(URL)).andRespond(withSuccess(
                """
                {"appnews":{"appid":570,"newsitems":[]}}
                """, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.fetch(730)).isInstanceOf(RestClientException.class);
    }

    @Test
    void reportsServerFailureWithoutImmediateRetries() {
        server.expect(requestTo(URL)).andRespond(withServerError());
        assertThatThrownBy(() -> client.fetch(730)).isInstanceOf(RestClientException.class);
        server.verify();
    }
}

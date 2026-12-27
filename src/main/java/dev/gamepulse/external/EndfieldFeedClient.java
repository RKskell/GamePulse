package dev.gamepulse.external;

import dev.gamepulse.dto.Announcement;
import org.springframework.stereotype.Component;

import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Component
public class EndfieldFeedClient {
    private static final int MAX_BYTES = 1024 * 1024;
    private final EndfieldFeed parser;

    public EndfieldFeedClient(EndfieldFeed parser) {
        this.parser = parser;
    }

    public List<Announcement> local(Path path) throws IOException {
        try (var input = Files.newInputStream(path)) {
            return read(input);
        }
    }

    public List<Announcement> remote(String url) throws IOException {
        // Never follow a feed entry, redirect, or arbitrary user-provided address.
        if (!url.matches("https://www[.]google[.]com/alerts/feeds/[0-9]{1,32}/[0-9]{1,32}")) {
            throw new IOException("Unsupported feed address");
        }
        var http = (HttpsURLConnection) URI.create(url).toURL().openConnection();
        http.setInstanceFollowRedirects(false);
        http.setConnectTimeout(4000);
        http.setReadTimeout(8000);
        http.setRequestProperty("Accept", "application/atom+xml, application/rss+xml, application/xml, text/xml");
        try {
            if (http.getResponseCode() != 200) throw new IOException("Feed unavailable");
            try (var input = http.getInputStream()) {
                return read(input);
            }
        } finally {
            http.disconnect();
        }
    }

    private List<Announcement> read(InputStream input) throws IOException {
        byte[] data = input.readNBytes(MAX_BYTES + 1);
        if (data.length > MAX_BYTES) throw new IOException("Oversized feed");
        return parser.parse(new ByteArrayInputStream(data));
    }
}

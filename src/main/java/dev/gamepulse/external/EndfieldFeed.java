package dev.gamepulse.external;

import dev.gamepulse.domain.NewsCategory;
import dev.gamepulse.dto.Announcement;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class EndfieldFeed {
    public static final String HOME = "https://endfield.gryphline.com/ko-kr/news";
    private static final Pattern ARTICLE = Pattern.compile(Pattern.quote(HOME) + "/([0-9]{1,32})/?");
    private static final Pattern HTML = Pattern.compile("<[^>]{1,500}>");

    public List<Announcement> parse(InputStream input) throws IOException {
        try {
            var factory = DocumentBuilderFactory.newDefaultNSInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setAttribute("jdk.xml.maxElementDepth", "40");
            var parser = factory.newDocumentBuilder();
            parser.setErrorHandler(new DefaultHandler() {
                @Override
                public void error(SAXParseException e) throws SAXException {
                    throw e;
                }
            });
            Element root = parser.parse(input).getDocumentElement();
            boolean atom = "feed".equals(root.getLocalName());
            Element channel = atom ? root : child(root, "channel");
            if (!atom && (!"rss".equals(root.getLocalName()) || channel == null)) {
                throw new IOException("Expected RSS or Atom");
            }
            var results = new LinkedHashMap<String, Announcement>();
            var entries = children(channel, atom ? "entry" : "item");
            for (var entry : entries) {
                try {
                    var notice = read(entry, atom);
                    if (notice != null) results.putIfAbsent(notice.externalId(), notice);
                } catch (IllegalArgumentException | DateTimeParseException ignored) {
                    // Do not log untrusted XML, URLs or feed credentials.
                }
            }
            if (!entries.isEmpty() && results.isEmpty()) throw new IOException("No valid official links");
            return List.copyOf(results.values());
        } catch (ParserConfigurationException | SAXException ex) {
            throw new IOException("Invalid XML feed");
        }
    }

    private Announcement read(Element entry, boolean atom) {
        String id = null;
        for (var link : children(entry, "link")) {
            String rel = link.getAttribute("rel");
            if (!rel.isBlank() && !"alternate".equals(rel)) continue;
            id = articleId(atom ? link.getAttribute("href") : link.getTextContent());
            if (id != null) break;
        }
        if (id == null) return null;
        String title = plain(value(entry, "title"));
        if (title.isBlank() || title.length() > 512) return null;
        String date = value(entry, atom ? "published" : "pubDate");
        if (atom && date.isBlank()) date = value(entry, "updated");
        Instant published = atom ? Instant.parse(date)
                : ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        if (published.getEpochSecond() <= 0 || published.getEpochSecond() > 253402300799L) return null;

        var tags = children(entry, "category").stream()
                .map(e -> atom ? e.getAttribute("term") : e.getTextContent().strip()).toList();
        String summary = value(entry, atom ? "summary" : "description");
        if (atom && summary.isBlank()) summary = value(entry, "content");
        String clues = title + " " + plain(summary.substring(0, Math.min(2048, summary.length())));
        return new Announcement(id, title, HOME + "/" + id, published, NewsCategory.official(clues, tags));
    }

    private static String articleId(String raw) {
        String target = raw.strip();
        if (target.startsWith("https://www.google.com/url?")) {
            String query = URI.create(target).getRawQuery();
            for (String param : query.split("&")) {
                if (param.startsWith("url=") || param.startsWith("q=")) {
                    target = URLDecoder.decode(param.substring(param.indexOf('=') + 1), StandardCharsets.UTF_8);
                    break;
                }
            }
        }
        var match = ARTICLE.matcher(target.split("[?#]", 2)[0]);
        return match.matches() ? match.group(1) : null;
    }

    private static String plain(String text) {
        return HTML.matcher(HtmlUtils.htmlUnescape(text)).replaceAll("").replaceAll("\\s+", " ").strip();
    }

    private static List<Element> children(Element node, String name) {
        var result = new ArrayList<Element>();
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element element && name.equals(element.getLocalName())) result.add(element);
        }
        return result;
    }

    private static Element child(Element node, String name) {
        return children(node, name).stream().findFirst().orElse(null);
    }

    private static String value(Element node, String name) {
        var item = child(node, name);
        return item == null ? "" : item.getTextContent().strip();
    }
}

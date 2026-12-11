package com.plagiarismchecker.service.search;

import com.plagiarismchecker.config.AppProperties;
import com.plagiarismchecker.service.TextExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * Downloads a search result and extracts its text with Tika (HTML, PDF, DOCX...). Only http(s)
 * addresses on public hosts are fetched, redirects are followed by hand and checked the same way, and
 * pages larger than {@code app.web-search.max-page-bytes} are cut off.
 */
@Component
public class PageFetcher {

    private static final Logger log = LoggerFactory.getLogger(PageFetcher.class);
    private static final int MAX_REDIRECTS = 4;

    public record FetchedPage(String url, String text) {
    }

    private final HttpClient http;
    private final TextExtractor extractor;
    private final boolean allowPrivate;
    private final int maxBytes;

    public PageFetcher(TextExtractor extractor, AppProperties properties) {
        this.extractor = extractor;
        this.allowPrivate = properties.webSearch().allowPrivateAddresses();
        this.maxBytes = properties.webSearch().maxPageBytes();
        this.http = HttpClient.newBuilder().proxy(ProxySelector.getDefault())
                .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).build();
    }

    public Optional<FetchedPage> fetch(String url) {
        try {
            URI uri = URI.create(url);
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                if (!allowed(uri)) {
                    log.info("Not fetching {}: not a public http(s) address", uri);
                    return Optional.empty();
                }
                HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
                        .header("User-Agent", "plagiarism-checker/0.2 (source check)")
                        .header("Accept", "text/html,application/xhtml+xml,application/pdf,text/plain;q=0.9,*/*;q=0.5")
                        .GET().build();
                HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
                int status = response.statusCode();
                if (status >= 300 && status < 400) {
                    try (InputStream ignored = response.body()) {
                        String location = response.headers().firstValue("Location").orElse(null);
                        if (location == null) {
                            return Optional.empty();
                        }
                        uri = uri.resolve(location);
                        continue;
                    }
                }
                if (status != 200) {
                    response.body().close();
                    log.info("Not using {}: HTTP {}", uri, status);
                    return Optional.empty();
                }
                byte[] body = readLimited(response.body(), maxBytes);
                String name = uri.getPath() == null || uri.getPath().isBlank() ? "page.html" : uri.getPath();
                String text = extractor.extract(body, name);
                return Optional.of(new FetchedPage(uri.toString(), text));
            }
            return Optional.empty();
        } catch (IOException | RuntimeException e) {
            log.info("Could not fetch {}: {}", url, e.getMessage());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    boolean allowed(URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null) {
            return false;
        }
        if (allowPrivate) {
            return true;
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                if (isPrivate(address)) {
                    return false;
                }
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static boolean isPrivate(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet6Address) {
            return (b[0] & 0xfe) == 0xfc; // fc00::/7 unique local
        }
        return (b[0] & 0xff) == 100 && (b[1] & 0xc0) == 64; // 100.64.0.0/10 carrier-grade NAT
    }

    private static byte[] readLimited(InputStream in, int max) throws IOException {
        try (in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16_384];
            int n;
            while ((n = in.read(buffer)) != -1 && out.size() < max) {
                out.write(buffer, 0, Math.min(n, max - out.size()));
            }
            return out.toByteArray();
        }
    }
}

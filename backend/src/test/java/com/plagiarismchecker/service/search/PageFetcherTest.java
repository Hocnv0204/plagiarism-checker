package com.plagiarismchecker.service.search;

import com.plagiarismchecker.config.AppProperties;
import com.plagiarismchecker.service.TextExtractor;
import com.plagiarismchecker.service.search.FixtureServer.Response;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class PageFetcherTest {

    private static PageFetcher fetcher(boolean allowPrivate) {
        AppProperties props = new AppProperties(null, 0, null, null, null, null, null,
                new AppProperties.WebSearch(null, null, null, allowPrivate, 1000, null, null), null);
        return new PageFetcher(new TextExtractor(props), props);
    }

    @Test
    void privateAndNonHttpAddressesAreRefused() throws Exception {
        PageFetcher f = fetcher(false);
        assertThat(f.allowed(URI.create("http://127.0.0.1/x"))).isFalse();
        assertThat(f.allowed(URI.create("http://localhost:8080/"))).isFalse();
        assertThat(f.allowed(URI.create("http://10.1.2.3/"))).isFalse();
        assertThat(f.allowed(URI.create("http://169.254.169.254/latest/meta-data"))).isFalse();
        assertThat(f.allowed(URI.create("file:///etc/passwd"))).isFalse();
        assertThat(f.allowed(URI.create("ftp://example.org/"))).isFalse();
        assertThat(PageFetcher.isPrivate(InetAddress.getByName("100.64.1.1"))).isTrue();
        assertThat(PageFetcher.isPrivate(InetAddress.getByName("fd00::1"))).isTrue();
        assertThat(PageFetcher.isPrivate(InetAddress.getByName("192.168.0.1"))).isTrue();
        assertThat(PageFetcher.isPrivate(InetAddress.getByName("93.184.216.34"))).isFalse();
        assertThat(f.fetch("http://127.0.0.1:1/never-requested")).isEmpty();
    }

    @Test
    void followsRedirectsExtractsTextAndCapsSize() throws Exception {
        String html = "<html><head><title>T</title><script>var x=1;</script></head><body><p>"
                + "Hello from the page. ".repeat(100) + "</p></body></html>";
        try (FixtureServer server = new FixtureServer(r -> r.path().equals("/start") ? Response.redirect("/article")
                : Response.of(200, "text/html", html))) {
            var page = fetcher(true).fetch(server.baseUrl() + "/start");
            assertThat(page).isPresent();
            assertThat(page.get().url()).endsWith("/article");
            assertThat(page.get().text()).contains("Hello from the page.").doesNotContain("var x");
            assertThat(page.get().text().length()).isLessThan(1000); // body cut at 1000 bytes
        }
    }
}

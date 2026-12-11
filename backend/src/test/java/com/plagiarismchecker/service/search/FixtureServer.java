package com.plagiarismchecker.service.search;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/** A tiny local HTTP server that answers with hand-written fixtures and records what it was sent. */
final class FixtureServer implements AutoCloseable {

    record Request(String method, String path, String query, String body, com.sun.net.httpserver.Headers headers) {
    }

    record Response(int status, String contentType, byte[] body, String location) {
        static Response json(String body) {
            return new Response(200, "application/json", body.getBytes(StandardCharsets.UTF_8), null);
        }

        static Response of(int status, String contentType, String body) {
            return new Response(status, contentType, body.getBytes(StandardCharsets.UTF_8), null);
        }

        static Response redirect(String location) {
            return new Response(302, "text/plain", new byte[0], location);
        }
    }

    private final HttpServer server;
    final List<Request> requests = Collections.synchronizedList(new ArrayList<>());

    FixtureServer(Function<Request, Response> handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> handle(exchange, handler));
        server.start();
    }

    private void handle(HttpExchange ex, Function<Request, Response> handler) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Request req = new Request(ex.getRequestMethod(), ex.getRequestURI().getPath(), ex.getRequestURI().getRawQuery(),
                body, ex.getRequestHeaders());
        requests.add(req);
        Response r = handler.apply(req);
        ex.getResponseHeaders().add("Content-Type", r.contentType());
        if (r.location() != null) {
            ex.getResponseHeaders().add("Location", r.location());
        }
        ex.sendResponseHeaders(r.status(), r.body().length == 0 ? -1 : r.body().length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(r.body());
        }
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}

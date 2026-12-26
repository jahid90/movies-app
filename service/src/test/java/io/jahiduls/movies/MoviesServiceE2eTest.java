package io.jahiduls.movies;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jahiduls.movies.configuration.Routes;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MoviesServiceE2eTest {

    private static final String API_KEY = "hermetic-e2e-key";

    private static HttpServer stubServer;
    private static final List<RecordedRequest> RECORDED_REQUESTS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger MOVIE_STATUS = new AtomicInteger(200);
    private static final AtomicReference<String> MOVIE_BODY = new AtomicReference<>("{\"page\":1,\"total_pages\":1,\"total_results\":0,\"results\":[]}");
    private static final AtomicInteger SERIES_STATUS = new AtomicInteger(200);
    private static final AtomicReference<String> SERIES_BODY = new AtomicReference<>("{\"page\":1,\"total_pages\":1,\"total_results\":0,\"results\":[]}");

    @Autowired
    private WebTestClient webTestClient;

    private static synchronized void ensureStubServerStarted() {
        if (stubServer != null) {
            return;
        }
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/discover/movie", exchange ->
                    handleStub(exchange, MOVIE_STATUS.get(), MOVIE_BODY.get()));
            server.createContext("/discover/tv", exchange ->
                    handleStub(exchange, SERIES_STATUS.get(), SERIES_BODY.get()));
            server.start();
            stubServer = server;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start local TMDB stub server", ex);
        }
    }

    private static void handleStub(HttpExchange exchange, int status, String body) throws IOException {
        RECORDED_REQUESTS.add(new RecordedRequest(
                exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                parseQuery(exchange.getRequestURI().getRawQuery())
        ));
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", MediaType.APPLICATION_JSON_VALUE);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) throws UnsupportedEncodingException {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> params = new LinkedHashMap<>();
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String key = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                String value = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                params.put(key, value);
            }
        }
        return params;
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        ensureStubServerStarted();
        registry.add("tmdb.base-url", () -> "http://127.0.0.1:" + stubServer.getAddress().getPort());
        registry.add("OMDB_API_KEY", () -> API_KEY);
    }

    @AfterAll
    static synchronized void stopStubServer() {
        if (stubServer != null) {
            stubServer.stop(0);
            stubServer = null;
        }
    }

    @BeforeEach
    void resetStub() {
        RECORDED_REQUESTS.clear();
        MOVIE_STATUS.set(200);
        MOVIE_BODY.set("{\"page\":1,\"total_pages\":1,\"total_results\":0,\"results\":[]}");
        SERIES_STATUS.set(200);
        SERIES_BODY.set("{\"page\":1,\"total_pages\":1,\"total_results\":0,\"results\":[]}");
    }

    @Test
    void pingEndpointRespondsWithoutCallingTmdb() {
        webTestClient.get()
                .uri("/ping")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("OK");

        assertThat(RECORDED_REQUESTS).isEmpty();
    }

    @Test
    void popularMoviesFlowCallsStubTmdbAndReturnsDeserializedJson() {
        MOVIE_BODY.set("{"
                + "\"page\":1,"
                + "\"total_pages\":4,"
                + "\"total_results\":80,"
                + "\"results\":[{"
                + "\"id\":101,"
                + "\"title\":\"Hermetic Horizon\","
                + "\"overview\":\"Local stub movie payload\","
                + "\"original_title\":\"Hermetic Horizon Original\","
                + "\"popularity\":42.5,"
                + "\"vote_count\":120,"
                + "\"vote_average\":8.3,"
                + "\"adult\":false,"
                + "\"video\":false,"
                + "\"poster_path\":\"/poster.jpg\","
                + "\"backdrop_path\":\"/backdrop.jpg\","
                + "\"release_date\":\"2026-01-15\","
                + "\"original_language\":\"en\","
                + "\"genre_ids\":[18,878]"
                + "}]}");

        webTestClient.get()
                .uri(Routes.MOVIES_ROOT + Routes.POPULAR_PATH)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.page").isEqualTo(1)
                .jsonPath("$.total_pages").isEqualTo(4)
                .jsonPath("$.total_results").isEqualTo(80)
                .jsonPath("$.results[0].id").isEqualTo(101)
                .jsonPath("$.results[0].title").isEqualTo("Hermetic Horizon")
                .jsonPath("$.results[0].original_title").isEqualTo("Hermetic Horizon Original")
                .jsonPath("$.results[0].release_date").isEqualTo("2026-01-15")
                .jsonPath("$.results[0].vote_average").isEqualTo(8.3)
                .jsonPath("$.results[0].genre_ids[0]").isEqualTo(18);

        assertThat(RECORDED_REQUESTS).hasSize(1);
        RecordedRequest req = RECORDED_REQUESTS.get(0);
        assertThat(req.method).isEqualTo("GET");
        assertThat(req.path).isEqualTo("/discover/movie");
        assertThat(req.queryParams)
                .containsEntry("api_key", API_KEY)
                .containsEntry("sort_by", "popularity.desc")
                .containsEntry("page", "1");
    }

    @Test
    void popularSeriesFlowCallsStubTmdbAndReturnsDeserializedJson() {
        SERIES_BODY.set("{"
                + "\"page\":1,"
                + "\"total_pages\":2,"
                + "\"total_results\":35,"
                + "\"results\":[{"
                + "\"id\":202,"
                + "\"name\":\"Local Signal\","
                + "\"original_name\":\"Local Signal Original\","
                + "\"overview\":\"Local stub series payload\","
                + "\"popularity\":31.2,"
                + "\"vote_count\":75,"
                + "\"vote_average\":7.9,"
                + "\"poster_path\":\"/tv-poster.jpg\","
                + "\"backdrop_path\":\"/tv-backdrop.jpg\","
                + "\"first_air_date\":\"2025-11-01\","
                + "\"original_language\":\"en\","
                + "\"origin_country\":[\"US\"],"
                + "\"genre_ids\":[10765]"
                + "}]}");

        webTestClient.get()
                .uri(Routes.SERIES_ROOT + Routes.POPULAR_PATH)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.page").isEqualTo(1)
                .jsonPath("$.total_pages").isEqualTo(2)
                .jsonPath("$.total_results").isEqualTo(35)
                .jsonPath("$.results[0].id").isEqualTo(202)
                .jsonPath("$.results[0].name").isEqualTo("Local Signal")
                .jsonPath("$.results[0].original_name").isEqualTo("Local Signal Original")
                .jsonPath("$.results[0].first_air_date").isEqualTo("2025-11-01")
                .jsonPath("$.results[0].origin_country[0]").isEqualTo("US");

        assertThat(RECORDED_REQUESTS).hasSize(1);
        RecordedRequest req = RECORDED_REQUESTS.get(0);
        assertThat(req.method).isEqualTo("GET");
        assertThat(req.path).isEqualTo("/discover/tv");
        assertThat(req.queryParams)
                .containsEntry("api_key", API_KEY)
                .containsEntry("sort_by", "popularity.desc")
                .containsEntry("page", "1");
    }

    @Test
    void upstreamTmdbFailureReturnsServerError() {
        MOVIE_STATUS.set(502);
        MOVIE_BODY.set("{\"status_message\":\"Upstream unavailable\"}");

        webTestClient.get()
                .uri(Routes.MOVIES_ROOT + Routes.POPULAR_PATH)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().is5xxServerError();

        assertThat(RECORDED_REQUESTS).hasSize(1);
        assertThat(RECORDED_REQUESTS.get(0).path).isEqualTo("/discover/movie");
    }

    private static final class RecordedRequest {
        private final String method;
        private final String path;
        private final Map<String, String> queryParams;

        private RecordedRequest(String method, String path, Map<String, String> queryParams) {
            this.method = method;
            this.path = path;
            this.queryParams = queryParams;
        }
    }
}

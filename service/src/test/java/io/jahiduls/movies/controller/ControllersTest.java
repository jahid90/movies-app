package io.jahiduls.movies.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.jahiduls.movies.configuration.Routes;
import io.jahiduls.movies.services.tmdb.movies.MoviesService;
import io.jahiduls.movies.services.tmdb.movies.discovery.Response;
import io.jahiduls.movies.services.tmdb.series.TvSeriesService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@WebFluxTest(controllers = {PingController.class, MoviesController.class, TvSeriesController.class})
class ControllersTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockBean
    private MoviesService moviesService;

    @MockBean
    private TvSeriesService tvSeriesService;

    @Test
    void pingReturnsOk() {
        webTestClient.get()
                .uri("/ping")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("OK");
    }

    @Test
    void moviesPopularDelegatesToMoviesService() {
        Response expected = new Response();
        when(moviesService.getPopular()).thenReturn(Mono.just(expected));

        webTestClient.get()
                .uri(Routes.MOVIES_ROOT + Routes.POPULAR_PATH)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .json("{}");

        verify(moviesService).getPopular();
    }

    @Test
    void seriesPopularDelegatesToTvSeriesService() {
        io.jahiduls.movies.services.tmdb.series.discovery.Response expected =
                new io.jahiduls.movies.services.tmdb.series.discovery.Response();
        when(tvSeriesService.getPopular()).thenReturn(Mono.just(expected));

        webTestClient.get()
                .uri(Routes.SERIES_ROOT + Routes.POPULAR_PATH)
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .json("{}");

        verify(tvSeriesService).getPopular();
    }
}

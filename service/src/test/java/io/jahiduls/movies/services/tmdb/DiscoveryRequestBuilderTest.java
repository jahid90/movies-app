package io.jahiduls.movies.services.tmdb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.jahiduls.movies.client.HttpClientFactory;
import io.jahiduls.movies.configuration.TmdbConfiguration;
import io.jahiduls.movies.services.tmdb.movies.MoviesService;
import io.jahiduls.movies.services.tmdb.movies.discovery.QueryParam;
import io.jahiduls.movies.services.tmdb.movies.discovery.Request;
import io.jahiduls.movies.services.tmdb.movies.discovery.RequestBuilder;
import io.jahiduls.movies.services.tmdb.movies.discovery.Response;
import io.jahiduls.movies.services.tmdb.movies.discovery.SortOrder;
import io.jahiduls.movies.services.tmdb.series.TvSeriesService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

class DiscoveryRequestBuilderTest {

    private static WebClient stubWebClient(String baseUrl, String jsonBody) {
        ExchangeFunction exchange = req -> Mono.just(
                ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body(jsonBody)
                        .build()
        );
        return WebClient.builder().baseUrl(baseUrl).exchangeFunction(exchange).build();
    }

    @Test
    void movieRequestBuilderConfiguresUriAndExecutes() {
        TmdbConfiguration config = mock(TmdbConfiguration.class);
        when(config.baseUrl()).thenReturn("https://api.themoviedb.org/3");
        when(config.token()).thenReturn("test-key");

        HttpClientFactory factory = mock(HttpClientFactory.class);
        WebClient stubClient = stubWebClient(
                "https://api.themoviedb.org/3/discover/movie",
                "{\"page\":2,\"total_pages\":10,\"total_results\":200,\"results\":[]}"
        );
        when(factory.webClientOf(anyString())).thenReturn(stubClient);

        RequestBuilder builder = new RequestBuilder(config, factory);
        Request request = builder.newRequest().sortByVoteAverageDesc().withPage(2).build();

        verify(factory).webClientOf("https://api.themoviedb.org/3/discover/movie");
        MultiValueMap<String, String> params = builder.getUriComponents().getQueryParams();
        assertThat(params.getFirst(QueryParam.API_KEY)).isEqualTo("test-key");
        assertThat(params.getFirst(QueryParam.SORT_BY)).isEqualTo(SortOrder.VOTE_AVERAGE_DESC);
        assertThat(params.getFirst(QueryParam.PAGE)).isEqualTo("2");

        Response response = request.execute().block();
        assertThat(response).isNotNull();
        assertThat(response.getPage()).isEqualTo(2);
        assertThat(response.getTotalPages()).isEqualTo(10);
        assertThat(response.getTotalResults()).isEqualTo(200);
        assertThat(response.getResults()).isEmpty();
    }

    @Test
    void seriesRequestBuilderConfiguresUriAndExecutes() {
        TmdbConfiguration config = mock(TmdbConfiguration.class);
        when(config.baseUrl()).thenReturn("https://api.themoviedb.org/3");
        when(config.token()).thenReturn("series-key");

        HttpClientFactory factory = mock(HttpClientFactory.class);
        WebClient stubClient = stubWebClient(
                "https://api.themoviedb.org/3/discover/tv",
                "{\"page\":1,\"total_pages\":5,\"total_results\":100,\"results\":[]}"
        );
        when(factory.webClientOf(anyString())).thenReturn(stubClient);

        io.jahiduls.movies.services.tmdb.series.discovery.RequestBuilder builder =
                new io.jahiduls.movies.services.tmdb.series.discovery.RequestBuilder(config, factory);
        io.jahiduls.movies.services.tmdb.series.discovery.Request request =
                builder.newRequest().sortByDefault().withPage(1).build();

        verify(factory).webClientOf("https://api.themoviedb.org/3/discover/tv");
        MultiValueMap<String, String> params = builder.getUriComponents().getQueryParams();
        assertThat(params.getFirst("api_key")).isEqualTo("series-key");
        assertThat(params.getFirst("sort_by")).isEqualTo("popularity.desc");
        assertThat(params.getFirst("page")).isEqualTo("1");

        io.jahiduls.movies.services.tmdb.series.discovery.Response response = request.execute().block();
        assertThat(response).isNotNull();
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getTotalResults()).isEqualTo(100);
    }

    @Test
    void moviesAndSeriesServicesBuildPopularRequestViaContext() {
        TmdbConfiguration config = mock(TmdbConfiguration.class);
        when(config.baseUrl()).thenReturn("https://api.themoviedb.org/3");
        when(config.token()).thenReturn("svc-key");

        HttpClientFactory factory = mock(HttpClientFactory.class);
        when(factory.webClientOf("https://api.themoviedb.org/3/discover/movie"))
                .thenReturn(stubWebClient("https://api.themoviedb.org/3/discover/movie", "{\"page\":1,\"results\":[]}"));
        when(factory.webClientOf("https://api.themoviedb.org/3/discover/tv"))
                .thenReturn(stubWebClient("https://api.themoviedb.org/3/discover/tv", "{\"page\":1,\"results\":[]}"));

        ApplicationContext ctx = mock(ApplicationContext.class);
        when(ctx.getBean(RequestBuilder.class)).thenReturn(new RequestBuilder(config, factory));
        when(ctx.getBean(io.jahiduls.movies.services.tmdb.series.discovery.RequestBuilder.class))
                .thenReturn(new io.jahiduls.movies.services.tmdb.series.discovery.RequestBuilder(config, factory));

        Response movieRes = new MoviesService(ctx).getPopular().block();
        assertThat(movieRes).isNotNull();
        assertThat(movieRes.getPage()).isEqualTo(1);

        io.jahiduls.movies.services.tmdb.series.discovery.Response seriesRes =
                new TvSeriesService(ctx).getPopular().block();
        assertThat(seriesRes).isNotNull();
        assertThat(seriesRes.getPage()).isEqualTo(1);
    }
}

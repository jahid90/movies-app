package io.jahiduls.movies.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TmdbConfiguration {

    private static final String DEFAULT_BASE_URL = "https://api.themoviedb.org/3";

    @Value("${OMDB_API_KEY}") private String token;
    @Value("${tmdb.base-url:" + DEFAULT_BASE_URL + "}") private String baseUrl = DEFAULT_BASE_URL;

    public String token() {
        return token;
    }

    public String baseUrl() {
        return baseUrl;
    }

}


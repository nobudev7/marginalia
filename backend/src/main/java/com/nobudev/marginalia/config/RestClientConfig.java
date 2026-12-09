package com.nobudev.marginalia.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class RestClientConfig {

    @Bean
    @Primary
    public RestClient restClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(30));

        return RestClient.builder()
                .requestFactory(requestFactory)
                .defaultHeader("User-Agent",
                        "Marginalia/1.0 (RSS Reader; +https://github.com/nobudev7/marginalia)")
                .defaultHeader("Accept",
                        "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
                .build();
    }

    @Bean("openGraphRestClient")
    public RestClient openGraphRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));

        return RestClient.builder()
                .requestFactory(requestFactory)
                .defaultHeader("User-Agent",
                        "Marginalia/1.0 (RSS Reader; +https://github.com/nobudev7/marginalia)")
                .defaultHeader("Accept",
                        "text/html, application/xhtml+xml;q=0.9, */*;q=0.8")
                .build();
    }

    @Bean("fullTextRestClient")
    public RestClient fullTextRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(12));

        return RestClient.builder()
                .requestFactory(requestFactory)
                .defaultHeader("User-Agent",
                        "Mozilla/5.0 (compatible; Marginalia/1.0; +https://github.com/nobudev7/marginalia)")
                .defaultHeader("Accept",
                        "text/html, application/xhtml+xml;q=0.9, */*;q=0.8")
                .defaultHeader("Accept-Language", "ja,en;q=0.8")
                .build();
    }
}

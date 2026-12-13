package com.example.product_services.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class OpenSearchConfig {
  @Bean
  RestClient openSearchRestClient(
    RestClient.Builder builder,
    @Value("\${opensearch.uri}") String uri,
    @Value("\${opensearch.connect-timeout-ms:500}") long connectTimeoutMs,
    @Value("\${opensearch.read-timeout-ms:2000}") long readTimeoutMs
  ) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
    requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
    return builder.baseUrl(uri).requestFactory(requestFactory).build();
  }
}

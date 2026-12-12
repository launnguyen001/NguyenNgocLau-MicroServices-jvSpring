package com.example.product_services.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class OpenSearchConfig {

  @Bean
  RestClient openSearchRestClient(
    RestClient.Builder builder,
    @Value("${opensearch.uri}") String uri
  ) {
    return builder.baseUrl(uri).build();
  }
}

package com.kartik.payflow.razorpay.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RazorpayHttpConfiguration {

    @Bean
    public RestClient razorpayRestClient() {
        SimpleClientHttpRequestFactory requestFactory =
                new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(5_000);
        requestFactory.setReadTimeout(10_000);

        return RestClient.builder()
                .baseUrl("https://api.razorpay.com/v1")
                .requestFactory(requestFactory)
                .build();
    }
}
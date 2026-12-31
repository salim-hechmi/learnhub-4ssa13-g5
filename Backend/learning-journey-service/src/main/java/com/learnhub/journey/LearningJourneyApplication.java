package com.learnhub.journey;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients
public class LearningJourneyApplication {

    public static void main(String[] args) {
        SpringApplication.run(LearningJourneyApplication.class, args);
    }
}

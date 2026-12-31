package tn.esprit.learnhub.livesession;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Microservice "Live Session et Mentoring" : séances de cours en direct, inscriptions et rendez-vous de mentorat. */
@SpringBootApplication
public class LiveSessionServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(LiveSessionServiceApplication.class, args);
    }
}

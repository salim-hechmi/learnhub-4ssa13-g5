package tn.esprit.learnhub.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.config.server.EnableConfigServer;

/**
 * Configuration centralisée de LearnHub (Spring Cloud Config Server).
 * <p>
 * Sert les fichiers du dossier {@code config-repo} : {@code application.yml} (commun à tous les clients)
 * et {@code <nom-du-service>.yml}. Un client les demande au démarrage via
 * {@code spring.config.import: optional:configserver:http://localhost:8888}.
 * Exemple : {@code GET http://localhost:8888/marketplace-service/default}.
 */
@SpringBootApplication
@EnableConfigServer
public class ConfigServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConfigServerApplication.class, args);
    }
}

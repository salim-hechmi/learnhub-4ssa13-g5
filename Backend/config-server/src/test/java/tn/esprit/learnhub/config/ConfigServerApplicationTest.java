package tn.esprit.learnhub.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Le Config Server sert bien le fichier du marketplace et le fichier commun. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "eureka.client.enabled=false")
class ConfigServerApplicationTest {

    @Autowired
    private TestRestTemplate rest;

    @Test
    @SuppressWarnings("unchecked")
    void servesMarketplaceConfiguration() {
        Map<String, Object> env = rest.getForObject("/marketplace-service/default", Map.class);
        List<Map<String, Object>> sources = (List<Map<String, Object>>) env.get("propertySources");

        assertThat(sources).extracting(s -> (String) s.get("name"))
                .anyMatch(n -> n.endsWith("config-repo/marketplace-service.yml"))
                .anyMatch(n -> n.endsWith("config-repo/application.yml"));
        Map<String, Object> marketplace = sources.stream()
                .filter(s -> ((String) s.get("name")).endsWith("marketplace-service.yml"))
                .findFirst().map(s -> (Map<String, Object>) s.get("source")).orElseThrow();
        assertThat(marketplace).containsEntry("marketplace.refund.window-days", 14);
    }
}

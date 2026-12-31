package tn.esprit.learnhub.assessment.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tn.esprit.learnhub.assessment.exception.JourneyUnavailableException;

/** Vrai appel HTTP vers un faux Journey : 200, 404, lenteur, puis ouverture du circuit. */
@SpringBootTest(properties = "learnhub.journey.circuit.open-duration=60s")
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DirtiesContext
class JourneyClientTest {

    private static HttpServer journey;
    private static volatile int status = 200;
    private static volatile long delayMs;
    private static final AtomicInteger calls = new AtomicInteger();

    @Autowired JourneyClient client;
    @Autowired Resilience4JCircuitBreakerFactory circuits;

    @DynamicPropertySource
    static void startFakeJourney(DynamicPropertyRegistry registry) throws IOException {
        journey = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        journey.setExecutor(Executors.newCachedThreadPool());
        journey.createContext("/api/enrollments/check", exchange -> {
            calls.incrementAndGet();
            try {
                Thread.sleep(delayMs);
                byte[] body = "{\"enrolled\":true,\"progress\":40}".getBytes();
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
            } catch (InterruptedException | IOException ignored) {
                // le client a coupé la connexion après son timeout
            } finally {
                exchange.close();
            }
        });
        journey.start();
        registry.add("spring.cloud.discovery.client.simple.instances.learning-journey-service[0].uri",
                () -> "http://localhost:" + journey.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        journey.stop(0);
    }

    @Test
    @Order(1)
    void inscrit() {
        assertThat(check().isEnrolled()).isTrue();
    }

    @Test
    @Order(2)
    void nonInscritNEstPasUnePanne() {
        status = 404;
        for (int i = 0; i < 5; i++) {
            assertThat(check().isEnrolled()).isFalse();
        }
        assertThat(state()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    @Order(3)
    void lenteurPuisCircuitOuvert() {
        status = 200;
        delayMs = 5_000;
        long start = System.nanoTime();
        assertThatThrownBy(this::check).isInstanceOf(JourneyUnavailableException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isBetween(Duration.ofMillis(1_800), Duration.ofMillis(3_500));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(this::check).isInstanceOf(JourneyUnavailableException.class);
        }
        assertThat(state()).isEqualTo(CircuitBreaker.State.OPEN);

        // Circuit ouvert : Journey n'est plus appele du tout
        int before = calls.get();
        assertThatThrownBy(this::check).isInstanceOf(JourneyUnavailableException.class);
        assertThat(calls.get()).isEqualTo(before);
    }

    private EnrollmentStatus check() {
        return client.check("Bearer x", "test", "student", 1L);
    }

    private CircuitBreaker.State state() {
        return circuits.getCircuitBreakerRegistry().getAllCircuitBreakers().iterator().next().getState();
    }
}

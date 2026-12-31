package tn.esprit.learnhub.gateway.loadbalancer;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.Response;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_LOADBALANCER_RESPONSE_ATTR;

/**
 * Ajoute à chaque réponse l'en-tête {@code X-Served-By} : l'instance Eureka choisie par le load balancer
 * (ex. {@code course-service:course-2}). Le front et Postman voient ainsi la répartition des requêtes
 * (Round Robin, Random, Weighted) sans appeler l'Actuator de chaque instance.
 */
@Component
public class ServedByHeaderFilter implements GlobalFilter, Ordered {

    public static final String HEADER = "X-Served-By";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        exchange.getResponse().beforeCommit(() -> {
            Response<ServiceInstance> chosen = exchange.getAttribute(GATEWAY_LOADBALANCER_RESPONSE_ATTR);
            if (chosen != null && chosen.hasServer()) {
                ServiceInstance instance = chosen.getServer();
                String id = instance.getInstanceId() != null
                        ? instance.getInstanceId()
                        : instance.getServiceId() + ":" + instance.getHost() + ":" + instance.getPort();
                exchange.getResponse().getHeaders().set(HEADER, id);
            }
            return Mono.empty();
        });
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}

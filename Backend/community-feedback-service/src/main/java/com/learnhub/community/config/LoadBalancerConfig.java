package com.learnhub.community.config;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.core.RandomLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ReactorLoadBalancer;
import org.springframework.cloud.loadbalancer.core.RoundRobinLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Configuration Spring Cloud LoadBalancer par service (Cours n°3 & Atelier n°6 - Question 3).
 * - Par défaut dans Spring Cloud LoadBalancer : RoundRobinLoadBalancer.
 * - Ici, user-service utilise RandomLoadBalancer si loadbalancer.user.strategy=random
 *   (configurable sans recompiler via USER_LB_STRATEGY=round-robin|random).
 *
 * IMPORTANT : la classe référencée par @LoadBalancerClient NE DOIT PAS porter @Configuration.
 */
@Configuration
@LoadBalancerClient(name = "user-service", configuration = LoadBalancerConfig.UserLoadBalancerStrategy.class)
public class LoadBalancerConfig {

    public static class UserLoadBalancerStrategy {
        @Bean
        ReactorLoadBalancer<ServiceInstance> userLoadBalancer(
                Environment environment,
                LoadBalancerClientFactory factory) {
            String name = environment.getProperty(LoadBalancerClientFactory.PROPERTY_NAME);
            String strategy = environment.getProperty("loadbalancer.user.strategy", "random");
            if ("round-robin".equalsIgnoreCase(strategy)) {
                return new RoundRobinLoadBalancer(
                        factory.getLazyProvider(name, ServiceInstanceListSupplier.class), name);
            }
            return new RandomLoadBalancer(
                    factory.getLazyProvider(name, ServiceInstanceListSupplier.class), name);
        }
    }
}

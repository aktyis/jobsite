package org.jobsite.host.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * INTERIM (Phase 1 step 1.1): health and info are public (Foundations 7.5); every other request is
 * denied until the kernel's security filter chain (stub mode, Foundations 5.8 and 8.2) exists.
 * Disable with {@code jobsite.security.interim.enabled=false} once {@code
 * KernelInfrastructureConfiguration} provides the real chain (step 1.4).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
    name = "jobsite.security.interim.enabled",
    havingValue = "true",
    matchIfMissing = true)
public class InterimSecurityConfiguration {

  @Bean
  @Order(Ordered.HIGHEST_PRECEDENCE)
  SecurityFilterChain actuatorPublicChain(HttpSecurity http) throws Exception {
    return http.securityMatcher("/actuator/health", "/actuator/health/**", "/actuator/info")
        .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
        .csrf(csrf -> csrf.disable())
        .build();
  }

  @Bean
  @Order(Ordered.LOWEST_PRECEDENCE)
  SecurityFilterChain denyEverythingElseChain(HttpSecurity http) throws Exception {
    return http.authorizeHttpRequests(auth -> auth.anyRequest().denyAll()).build();
  }
}

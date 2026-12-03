package org.jobsite.buildingblocks.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.firewall.RequestRejectedHandler;

/**
 * The kernel's security filter chain (Foundations §8; questions.md §K P1-KRN-S7).
 *
 * <ul>
 *   <li>Stateless: no session, no cookies; CSRF disabled; no form login or basic auth.
 *   <li>{@code jobsite.security.mode=stub}: {@code X-Stub-User} header; allowed only with the
 *       profiles {@code local}, {@code docker} or {@code it}, refused at startup otherwise.
 *   <li>{@code jobsite.security.mode=oidc}: OAuth2 resource server (JWT; issuer configured with the
 *       standard {@code spring.security.oauth2.resourceserver.jwt.*} properties).
 *   <li>Health and info are public; other actuator endpoints need ADMIN, which is granted only with
 *       verified MFA (inbox dead-letter tool, §6.3, questions.md §N Q-SAGA-02; the same chain
 *       guards the separate management port). {@code /api/v1/admin/**} needs an authenticated
 *       caller and MFA for administrative roles. Everything else is authorized per method:
 *       {@code @PreAuthorize} or {@code @PublicEndpoint} (R17).
 *   <li>401 {@code COMMON_UNAUTHENTICATED}, 403 {@code COMMON_FORBIDDEN} / {@code
 *       COMMON_MFA_REQUIRED} as problem+json.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfiguration {

  /** Property selecting the authentication mode. */
  public static final String MODE_PROPERTY = "jobsite.security.mode";

  /** Fail closed: without an explicit mode the API expects JWTs (§L P1-REV-SEC). */
  public static final String DEFAULT_MODE = "oidc";

  @Bean
  CurrentUser currentUser() {
    return new SpringSecurityCurrentUser();
  }

  /** Nothing authenticates through a global manager (header stub or JWT provider instead). */
  @Bean
  AuthenticationManager kernelAuthenticationManager() {
    return authentication -> {
      throw new ProviderNotFoundException("no global authentication provider (stateless API)");
    };
  }

  /** Requests rejected by the firewall get problem+json, not Boot's error JSON. */
  @Bean
  RequestRejectedHandler requestRejectedHandler(
      ProblemFactory problemFactory, ObjectMapper objectMapper) {
    ProblemResponseWriter problems = new ProblemResponseWriter(problemFactory, objectMapper);
    return (request, response, ex) ->
        problems.write(
            request,
            response,
            HttpStatus.BAD_REQUEST,
            CommonCodes.MALFORMED_REQUEST,
            "The request could not be read.");
  }

  @Bean
  SecurityFilterChain kernelSecurityFilterChain(
      HttpSecurity http,
      Environment environment,
      ProblemFactory problemFactory,
      ObjectMapper objectMapper,
      CurrentUser currentUser,
      ObjectProvider<AuthenticatedRequestRefiner> refiners)
      throws Exception {
    String mode = environment.getProperty(MODE_PROPERTY, DEFAULT_MODE);
    List<AuthenticatedRequestRefiner> refinerBeans = refiners.orderedStream().toList();
    if (refinerBeans.size() > 1) {
      throw new IllegalStateException(
          "at most one AuthenticatedRequestRefiner bean is allowed, found " + refinerBeans.size());
    }
    ProblemResponseWriter problems = new ProblemResponseWriter(problemFactory, objectMapper);
    AuthenticationEntryPoint entryPoint =
        (request, response, ex) ->
            problems.write(
                request,
                response,
                HttpStatus.UNAUTHORIZED,
                CommonCodes.UNAUTHENTICATED,
                "Authentication is required.");
    AccessDeniedHandler accessDenied =
        (request, response, ex) -> {
          Actor actor = currentUser.actor();
          boolean mfa = actor.isAdministrative() && !actor.mfaVerified();
          problems.write(
              request,
              response,
              HttpStatus.FORBIDDEN,
              mfa ? CommonCodes.MFA_REQUIRED : CommonCodes.FORBIDDEN,
              mfa ? "Multi-factor authentication is required." : "Access is denied.");
        };

    http.csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .requestCache(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .anonymous(a -> a.principal("guest").authorities("ROLE_GUEST"))
        .exceptionHandling(
            e -> e.authenticationEntryPoint(entryPoint).accessDeniedHandler(accessDenied))
        .authorizeHttpRequests(a ->
            a.requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info")
                .permitAll()
                .requestMatchers("/actuator", "/actuator/**")
                .hasRole("ADMIN")
                .requestMatchers("/api/v1/admin", "/api/v1/admin/**")
                .authenticated()
                .anyRequest()
                .permitAll())
        .addFilterBefore(new AdminMfaFilter(currentUser, problems), AuthorizationFilter.class);
    if (!refinerBeans.isEmpty()) {
      http.addFilterBefore(
          new RequestRefinementFilter(refinerBeans.get(0), problems), AdminMfaFilter.class);
    }

    switch (mode) {
      case "stub" -> {
        StubModeGuard.requireStubAllowed(environment);
        http.addFilterBefore(
            new StubAuthenticationFilter(problems), AnonymousAuthenticationFilter.class);
      }
      case "oidc" ->
          http.oauth2ResourceServer(o ->
              o.authenticationEntryPoint(entryPoint)
                  .jwt(j -> j.jwtAuthenticationConverter(new JwtActorConverter())));
      default ->
          throw new IllegalStateException(
              MODE_PROPERTY + " must be 'stub' or 'oidc', was '" + mode + "'");
    }
    return http.build();
  }
}

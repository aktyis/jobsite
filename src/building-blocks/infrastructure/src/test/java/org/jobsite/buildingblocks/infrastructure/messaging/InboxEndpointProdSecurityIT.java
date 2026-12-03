package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.infrastructure.KernelInfrastructureConfiguration;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * questions.md §N Q-SAGA-02 in the production configuration: no active profile, OIDC security,
 * management server on its own port. The inbox dead-letter tool answers only on the management
 * port, only to ADMIN with MFA, and logs every replay with the admin ID.
 *
 * <p>Test JWTs are {@code <ROLE>.<mfa|nomfa>.<uuid>}, decoded by a test {@link JwtDecoder}.
 */
@SpringBootTest(
    classes = InboxEndpointProdSecurityIT.ProdApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.flyway.enabled=false",
      "jobsite.security.mode=oidc",
      "management.server.port=0",
      "management.endpoints.web.exposure.include=health,inbox"
    })
@ExtendWith(OutputCaptureExtension.class)
class InboxEndpointProdSecurityIT {

  static final ModuleId MODULE = new ModuleId("dlq-secured");
  static final String HANDLER = "DlqSecuredHandler";

  /** Production-like composition root: the kernel exactly as the host imports it. */
  @SpringBootConfiguration
  @EnableAutoConfiguration
  @ImportTestcontainers(PostgresTestContainer.class)
  @Import(KernelInfrastructureConfiguration.class)
  static class ProdApplication {

    @Bean
    ModuleDescriptor dlqSecuredModule() {
      return ModuleDescriptor.of(MODULE);
    }

    @Bean
    JwtDecoder testJwtDecoder() {
      return token -> {
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
          throw new BadJwtException("malformed test token");
        }
        Instant now = Instant.now();
        return Jwt.withTokenValue(token)
            .header("alg", "none")
            .subject(parts[2])
            .claim("realm_access", Map.of("roles", List.of(parts[0])))
            .claim("amr", List.of("mfa".equals(parts[1]) ? "mfa" : "pwd"))
            .issuedAt(now)
            .expiresAt(now.plusSeconds(300))
            .build();
      };
    }
  }

  @LocalServerPort int appPort;
  @LocalManagementPort int managementPort;
  @Autowired JdbcClient jdbc;

  private final HttpClient http = HttpClient.newHttpClient();
  private final UUID adminId = UUID.randomUUID();

  private HttpResponse<String> call(int port, String method, String path, String token)
      throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .method(method, HttpRequest.BodyPublishers.noBody());
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  private String adminMfa() {
    return "ADMIN.mfa." + adminId;
  }

  @Test
  @DisplayName("the management server runs on its own port")
  void separatePorts() {
    assertThat(managementPort).isPositive().isNotEqualTo(appPort);
  }

  @Test
  @DisplayName("without a token the dead-letter list is 401 on the management port")
  void unauthenticated() throws Exception {
    assertThat(call(managementPort, "GET", "/actuator/inbox", null).statusCode()).isEqualTo(401);
  }

  @Test
  @DisplayName("ADMIN without MFA is denied with COMMON_MFA_REQUIRED")
  void adminWithoutMfa() throws Exception {
    HttpResponse<String> list =
        call(managementPort, "GET", "/actuator/inbox", "ADMIN.nomfa." + adminId);
    HttpResponse<String> replay =
        call(
            managementPort,
            "POST",
            "/actuator/inbox/" + MODULE.folder() + "/" + UUID.randomUUID() + "/h/replay",
            "ADMIN.nomfa." + adminId);

    assertThat(list.statusCode()).isEqualTo(403);
    assertThat(list.body()).contains("COMMON_MFA_REQUIRED");
    assertThat(replay.statusCode()).isEqualTo(403);
  }

  @Test
  @DisplayName("a non-admin role with MFA is denied")
  void nonAdmin() throws Exception {
    HttpResponse<String> response =
        call(managementPort, "GET", "/actuator/inbox", "SEEKER.mfa." + UUID.randomUUID());

    assertThat(response.statusCode()).isEqualTo(403);
    assertThat(response.body()).contains("COMMON_FORBIDDEN");
  }

  @Test
  @DisplayName("ADMIN with MFA lists dead letters on the management port")
  void adminWithMfaLists() throws Exception {
    HttpResponse<String> response = call(managementPort, "GET", "/actuator/inbox", adminMfa());

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).contains(MODULE.folder());
  }

  @Test
  @DisplayName("the dead-letter tool is not reachable on the application port, even for ADMIN+MFA")
  void notOnAppPort() throws Exception {
    UUID eventId = insertDead();

    HttpResponse<String> list = call(appPort, "GET", "/actuator/inbox", adminMfa());
    HttpResponse<String> replay = call(appPort, "POST", replayPath(eventId), adminMfa());

    assertThat(list.statusCode()).isEqualTo(404);
    assertThat(replay.statusCode()).isEqualTo(404);
    assertThat(status(eventId)).isEqualTo("DEAD");
  }

  @Test
  @DisplayName(
      "an ADMIN+MFA replay on the management port succeeds and is logged with the admin ID")
  void replayLogged(CapturedOutput output) throws Exception {
    UUID eventId = insertDead();

    HttpResponse<String> response = call(managementPort, "POST", replayPath(eventId), adminMfa());

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).contains("RECEIVED");
    assertThat(output.getAll())
        .contains("inbox replay adminId=" + adminId)
        .contains("eventId=" + eventId)
        .contains("outcome=REPLAYED");
  }

  @Test
  @DisplayName("a replay of an unknown row is 404 and still logged with the admin ID")
  void unknownReplayLogged(CapturedOutput output) throws Exception {
    UUID eventId = UUID.randomUUID();

    HttpResponse<String> response = call(managementPort, "POST", replayPath(eventId), adminMfa());

    assertThat(response.statusCode()).isEqualTo(404);
    assertThat(output.getAll())
        .contains("inbox replay adminId=" + adminId)
        .contains("eventId=" + eventId)
        .contains("outcome=NOT_FOUND");
  }

  private static String replayPath(UUID eventId) {
    return "/actuator/inbox/" + MODULE.folder() + "/" + eventId + "/" + HANDLER + "/replay";
  }

  private String status(UUID eventId) {
    return jdbc.sql("SELECT status FROM " + MODULE.schema() + ".inbox WHERE event_id = :id")
        .param("id", eventId)
        .query(String.class)
        .single();
  }

  private UUID insertDead() {
    UUID eventId = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO "
                + MODULE.schema()
                + ".inbox (event_id, handler_name, source_module, source_position, event_type,"
                + " event_version, aggregate_type, aggregate_id, occurred_at, correlation_id,"
                + " payload, status, attempts, received_at) VALUES (:id, :handler, 'source',"
                + " 1, 'Fixture', 1, 'Fixture', :agg, :at, :corr, CAST('{}' AS jsonb), 'DEAD',"
                + " 3, :at)")
        .param("id", eventId)
        .param("handler", HANDLER)
        .param("agg", eventId.toString())
        .param("at", Instant.now().atOffset(ZoneOffset.UTC))
        .param("corr", UUID.randomUUID())
        .update();
    return eventId;
  }
}

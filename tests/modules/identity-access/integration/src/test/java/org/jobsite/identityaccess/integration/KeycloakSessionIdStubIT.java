package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.infrastructure.adapter.KeycloakExternalIdentityProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * P3-PH5-C (T-BC01-C13 to C16): the Keycloak adapter takes the session id of the issued tokens from
 * the {@code sid} claim of the exchanged access token. Runs against a stub HTTP server (JDK {@link
 * HttpServer}) that answers the admin token request and the token exchange with a crafted JWT, so
 * it needs no Docker (the real-Keycloak contract is {@code KeycloakIdentityProviderContractIT}).
 */
@Tag("BC-01")
class KeycloakSessionIdStubIT {

  private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");
  private static final UserAccountId USER =
      new UserAccountId(UUID.fromString("00000000-0000-4000-b000-000000000042"));
  private static final SessionId GENERATED =
      new SessionId(UUID.fromString("00000000-0000-4000-a000-0000000000aa"));
  private static final UUID KC_SID = UUID.fromString("5eed0000-0000-4000-8000-00000000c001");

  private HttpServer server;
  private volatile String exchangedAccessToken;
  private final List<String> requestBodies = new CopyOnWriteArrayList<>();
  private KeycloakExternalIdentityProvider adapter;

  @BeforeEach
  void startStub() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/realms/jobsite/protocol/openid-connect/token",
        exchange -> {
          String body =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          requestBodies.add(body);
          String json =
              body.contains("grant_type=client_credentials")
                  ? "{\"access_token\":\"admin-token\",\"expires_in\":60}"
                  : "{\"access_token\":\""
                      + exchangedAccessToken
                      + "\",\"expires_in\":300,\"token_type\":\"Bearer\"}";
          byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
    server.start();
    adapter =
        new KeycloakExternalIdentityProvider(
            RestClient.builder(),
            "http://127.0.0.1:" + server.getAddress().getPort(),
            "jobsite",
            "jobsite-iam",
            "it-secret",
            Clock.fixed(NOW, ZoneOffset.UTC),
            "it-mfa-secret-0123456789abcdef");
  }

  @AfterEach
  void stopStub() {
    server.stop(0);
  }

  private static String jwt(String payloadJson) {
    Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
    return enc.encodeToString(
            "{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8))
        + "."
        + enc.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8))
        + "."
        + enc.encodeToString("signature".getBytes(StandardCharsets.UTF_8));
  }

  private IssuedTokens issue(String accessToken) {
    exchangedAccessToken = accessToken;
    Result<IssuedTokens> result =
        adapter.issueTokens(USER, GENERATED, Set.of(Role.JOB_SEEKER), false);
    assertThat(result.isSuccess()).as("issueTokens -> %s", result).isTrue();
    return result.value();
  }

  private java.util.Map<String, String> tokenExchangeForm() {
    String body =
        requestBodies.stream()
            .filter(b -> !b.contains("grant_type=client_credentials"))
            .reduce((first, second) -> second)
            .orElseThrow();
    java.util.Map<String, String> form = new java.util.HashMap<>();
    for (String pair : body.split("&")) {
      String[] kv = pair.split("=", 2);
      form.put(
          java.net.URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
          java.net.URLDecoder.decode(kv.length > 1 ? kv[1] : "", StandardCharsets.UTF_8));
    }
    return form;
  }

  @Test
  @DisplayName(
      "T-BC01-C13 a UUID sid claim of the exchanged access token becomes IssuedTokens.sessionId")
  void uuidSidIsReturned() {
    String access = jwt("{\"sub\":\"" + USER + "\",\"sid\":\"" + KC_SID + "\",\"exp\":4102444800}");

    IssuedTokens tokens = issue(access);

    assertThat(tokens.sessionId()).isEqualTo(new SessionId(KC_SID));
    assertThat(tokens.sessionId()).isNotEqualTo(GENERATED);
    assertThat(tokens.accessToken()).isEqualTo(access);
    assertThat(tokens.expiresAt()).isEqualTo(NOW.plusSeconds(300));
    java.util.Map<String, String> exchange = tokenExchangeForm();
    assertThat(exchange)
        .containsEntry("grant_type", "urn:ietf:params:oauth:grant-type:token-exchange")
        .containsEntry("requested_subject", USER.value().toString())
        .containsEntry("subject_token", "admin-token")
        .containsEntry("requested_token_type", "urn:ietf:params:oauth:token-type:access_token");
  }

  @Test
  @DisplayName(
      "T-BC01-C14 an access token without a sid claim gives sessionId null (generated id is kept)")
  void missingSidGivesNull() {
    IssuedTokens tokens = issue(jwt("{\"sub\":\"" + USER + "\",\"exp\":4102444800}"));

    assertThat(tokens.sessionId()).isNull();
    assertThat(tokens.accessToken()).isNotBlank();
  }

  @Test
  @DisplayName("T-BC01-C15 a sid claim that is not a UUID gives sessionId null")
  void nonUuidSidGivesNull() {
    IssuedTokens tokens =
        issue(jwt("{\"sub\":\"" + USER + "\",\"sid\":\"not-a-uuid\",\"exp\":4102444800}"));

    assertThat(tokens.sessionId()).isNull();
  }

  @Test
  @DisplayName("T-BC01-C16 a sid claim that is not a string (number) gives sessionId null")
  void nonStringSidGivesNull() {
    IssuedTokens tokens = issue(jwt("{\"sub\":\"" + USER + "\",\"sid\":12345,\"exp\":4102444800}"));

    assertThat(tokens.sessionId()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC01-C17 an opaque access token (no dots) gives sessionId null; the tokens are still returned")
  void opaqueTokenGivesNull() {
    IssuedTokens tokens = issue("opaque-token-without-dots");

    assertThat(tokens.sessionId()).isNull();
    assertThat(tokens.accessToken()).isEqualTo("opaque-token-without-dots");
  }

  @Test
  @DisplayName(
      "T-BC01-C18 a 3-part token whose payload is not base64url JSON gives sessionId null; the tokens are still returned")
  void unparsablePayloadGivesNull() {
    Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
    String notJson =
        "aGVhZGVy."
            + enc.encodeToString("this is not json".getBytes(StandardCharsets.UTF_8))
            + ".c2ln";
    String notBase64 = "aGVhZGVy.@@@-not-base64-@@@.c2ln";

    IssuedTokens first = issue(notJson);
    IssuedTokens second = issue(notBase64);

    assertThat(first.sessionId()).isNull();
    assertThat(first.accessToken()).isEqualTo(notJson);
    assertThat(second.sessionId()).isNull();
    assertThat(second.accessToken()).isEqualTo(notBase64);
  }
}

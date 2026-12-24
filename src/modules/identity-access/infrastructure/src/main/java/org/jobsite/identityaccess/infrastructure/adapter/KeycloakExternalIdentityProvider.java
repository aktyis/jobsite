package org.jobsite.identityaccess.infrastructure.adapter;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * {@link ExternalIdentityProvider} over the Keycloak admin REST API ({@code
 * jobsite.adapters.identity-provider=keycloak}; package §5.1, Q-BC01-P07). The Keycloak username is
 * the {@code UserAccountId}; passwords are checked with the direct grant of the confidential
 * client; tokens are issued by token exchange (impersonation) for the user. The TOTP secret is kept
 * AES-GCM encrypted in a user attribute and checked locally ({@link TotpSupport}). Transport errors
 * and 5xx answers map to {@code IDENTITY_ACCESS_PROVIDER_UNAVAILABLE}.
 */
public class KeycloakExternalIdentityProvider implements ExternalIdentityProvider {

  private static final Logger LOG = LoggerFactory.getLogger(KeycloakExternalIdentityProvider.class);
  private static final String TOTP_ATTRIBUTE = "jobsite_totp";
  private static final String TOTP_CONFIRMED_ATTRIBUTE = "jobsite_totp_confirmed";
  private static final ParameterizedTypeReference<Map<String, Object>> MAP =
      new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST =
      new ParameterizedTypeReference<>() {};

  private final RestClient http;
  private final String realm;
  private final String clientId;
  private final String clientSecret;
  private final Clock clock;
  private final TotpSupport totp;

  public KeycloakExternalIdentityProvider(
      RestClient.Builder builder,
      String baseUrl,
      String realm,
      String clientId,
      String clientSecret,
      Clock clock,
      String totpSecret) {
    this.http = builder.baseUrl(Objects.requireNonNull(baseUrl, "baseUrl")).build();
    this.realm = Objects.requireNonNull(realm, "realm");
    this.clientId = Objects.requireNonNull(clientId, "clientId");
    this.clientSecret = Objects.requireNonNull(clientSecret, "clientSecret");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.totp = new TotpSupport(clock, totpSecret);
  }

  // ---------------------------------------------------------------- plumbing

  private <T> Result<T> call(Supplier<Result<T>> action) {
    try {
      return action.get();
    } catch (UnknownUserException e) {
      return Result.failure(IdentityAccessErrors.accountNotFound());
    } catch (RestClientException | IllegalStateException e) {
      return Result.failure(IdentityAccessErrors.providerUnavailable());
    }
  }

  /** The user is missing in Keycloak: not an outage, so never retried as one (S7b). */
  private static final class UnknownUserException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    UnknownUserException() {
      super("unknown user", null, false, false);
    }
  }

  private String adminToken() {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "client_credentials");
    form.add("client_id", clientId);
    form.add("client_secret", clientSecret);
    Map<String, Object> token = tokenRequest(form);
    return String.valueOf(token.get("access_token"));
  }

  private Map<String, Object> tokenRequest(MultiValueMap<String, String> form) {
    Map<String, Object> body =
        http.post()
            .uri("/realms/{realm}/protocol/openid-connect/token", realm)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(MAP);
    if (body == null) {
      throw new IllegalStateException("empty token response");
    }
    return body;
  }

  private Optional<Map<String, Object>> user(UserAccountId id, String token) {
    List<Map<String, Object>> users =
        http.get()
            .uri(
                "/admin/realms/{realm}/users?username={u}&exact=true&briefRepresentation=false",
                realm,
                id.value().toString())
            .headers(h -> h.setBearerAuth(token))
            .retrieve()
            .body(LIST);
    return users == null || users.isEmpty() ? Optional.empty() : Optional.of(users.get(0));
  }

  private Map<String, Object> requireUser(UserAccountId id, String token) {
    return user(id, token).orElseThrow(UnknownUserException::new);
  }

  private void update(String kcId, Map<String, Object> representation, String token) {
    http.put()
        .uri("/admin/realms/{realm}/users/{id}", realm, kcId)
        .headers(h -> h.setBearerAuth(token))
        .contentType(MediaType.APPLICATION_JSON)
        .body(representation)
        .retrieve()
        .toBodilessEntity();
  }

  // ---------------------------------------------------------------- port

  @Override
  public Result<Void> createUser(UserAccountId id, LoginIdentity identity, RawPassword password) {
    return call(() -> {
      String token = adminToken();
      Map<String, Object> rep = new HashMap<>();
      rep.put("username", id.value().toString());
      rep.put("enabled", true);
      // Keycloak 24+ user profile requires a first and last name for the direct grant; IAM keeps
      // no names (data minimisation), so neutral placeholders are stored.
      rep.put("firstName", "JobSite");
      rep.put("lastName", "User");
      if (identity.email() != null) {
        rep.put("email", identity.email().value());
        rep.put("emailVerified", false);
      }
      if (identity.mobile() != null) {
        rep.put("attributes", Map.of("mobile", List.of(identity.mobile().value())));
      }
      if (password != null) {
        rep.put("credentials", List.of(credential(password)));
      }
      http.post()
          .uri("/admin/realms/{realm}/users", realm)
          .headers(h -> h.setBearerAuth(token))
          .contentType(MediaType.APPLICATION_JSON)
          .body(rep)
          .retrieve()
          .toBodilessEntity();
      return Result.success();
    });
  }

  private static Map<String, Object> credential(RawPassword password) {
    return Map.of("type", "password", "value", new String(password.value()), "temporary", false);
  }

  @Override
  public Result<Void> setPassword(UserAccountId id, RawPassword password) {
    return call(() -> {
      String token = adminToken();
      String kcId = String.valueOf(requireUser(id, token).get("id"));
      http.put()
          .uri("/admin/realms/{realm}/users/{id}/reset-password", realm, kcId)
          .headers(h -> h.setBearerAuth(token))
          .contentType(MediaType.APPLICATION_JSON)
          .body(credential(password))
          .retrieve()
          .toBodilessEntity();
      return Result.success();
    });
  }

  @Override
  public Result<Void> verifyPassword(UserAccountId id, RawPassword password) {
    return call(() -> {
      MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
      form.add("grant_type", "password");
      form.add("client_id", clientId);
      form.add("client_secret", clientSecret);
      form.add("username", id.value().toString());
      form.add("password", password == null ? "" : new String(password.value()));
      form.add("scope", "openid");
      try {
        tokenRequest(form);
        return Result.success();
      } catch (HttpClientErrorException e) {
        if (isCredentialError(e.getStatusCode())) {
          return Result.failure(IdentityAccessErrors.invalidCredentials());
        }
        throw e;
      }
    });
  }

  private static boolean isCredentialError(HttpStatusCode status) {
    return status.value() == 400 || status.value() == 401;
  }

  @Override
  public Result<IssuedTokens> issueTokens(
      UserAccountId id, SessionId sessionId, Set<Role> roles, boolean mfaVerified) {
    return call(() -> {
      MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
      form.add("grant_type", "urn:ietf:params:oauth:grant-type:token-exchange");
      form.add("client_id", clientId);
      form.add("client_secret", clientSecret);
      form.add("subject_token", adminToken());
      form.add("requested_subject", id.value().toString());
      form.add("requested_token_type", "urn:ietf:params:oauth:token-type:access_token");
      form.add("scope", "openid");
      Map<String, Object> token = tokenRequest(form);
      Object expiresIn = token.get("expires_in");
      long seconds = expiresIn instanceof Number n ? n.longValue() : 300L;
      Object idToken = token.get("id_token");
      String access = String.valueOf(token.get("access_token"));
      SessionId providerSession = AccessTokenSession.sessionIdOf(access);
      if (providerSession == null) {
        LOG.warn(
            "Keycloak token for user account {} has no usable sid; the generated session id is used",
            id.value());
      }
      return Result.success(
          new IssuedTokens(
              access,
              idToken == null ? access : String.valueOf(idToken),
              Instant.now(clock).plusSeconds(seconds),
              providerSession));
    });
  }

  @Override
  public Result<MfaEnrollment> beginTotpEnrollment(UserAccountId id) {
    return call(() -> {
      String token = adminToken();
      Map<String, Object> user = requireUser(id, token);
      String secret = totp.newSecret();
      Map<String, Object> rep = withAttributes(user, totp.encrypt(secret), "false");
      update(String.valueOf(user.get("id")), rep, token);
      return Result.success(new MfaEnrollment(TotpSupport.uri(id, secret), secret));
    });
  }

  @Override
  public Result<Void> confirmTotpEnrollment(UserAccountId id, String code) {
    return call(() -> {
      String token = adminToken();
      Map<String, Object> user = requireUser(id, token);
      Optional<String> secret = attribute(user, TOTP_ATTRIBUTE).map(totp::decrypt);
      if (secret.isEmpty() || !totp.matches(secret.get(), code)) {
        return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
      }
      update(
          String.valueOf(user.get("id")),
          withAttributes(user, attribute(user, TOTP_ATTRIBUTE).orElseThrow(), "true"),
          token);
      return Result.success();
    });
  }

  @Override
  public Result<Void> verifyTotp(UserAccountId id, String code) {
    return call(() -> {
      Map<String, Object> user = requireUser(id, adminToken());
      boolean confirmed =
          attribute(user, TOTP_CONFIRMED_ATTRIBUTE).map("true"::equals).orElse(false);
      Optional<String> secret = attribute(user, TOTP_ATTRIBUTE).map(totp::decrypt);
      if (!confirmed || secret.isEmpty() || !totp.matches(secret.get(), code)) {
        return Result.failure(IdentityAccessErrors.mfaCodeInvalid());
      }
      return Result.success();
    });
  }

  @SuppressWarnings("unchecked")
  private static Optional<String> attribute(Map<String, Object> user, String name) {
    if (user.get("attributes") instanceof Map<?, ?> attributes
        && attributes.get(name) instanceof List<?> values
        && !values.isEmpty()) {
      return Optional.of(String.valueOf(((List<Object>) values).get(0)));
    }
    return Optional.empty();
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> withAttributes(
      Map<String, Object> user, String encrypted, String confirmed) {
    Map<String, Object> rep = new HashMap<>(user);
    Map<String, Object> attributes = new HashMap<>();
    if (user.get("attributes") instanceof Map<?, ?> existing) {
      attributes.putAll((Map<String, Object>) existing);
    }
    attributes.put(TOTP_ATTRIBUTE, new ArrayList<>(List.of(encrypted)));
    attributes.put(TOTP_CONFIRMED_ATTRIBUTE, new ArrayList<>(List.of(confirmed)));
    rep.put("attributes", attributes);
    return rep;
  }

  @Override
  public Result<Void> enableUser(UserAccountId id) {
    return setEnabled(id, true);
  }

  @Override
  public Result<Void> disableUser(UserAccountId id) {
    return setEnabled(id, false);
  }

  private Result<Void> setEnabled(UserAccountId id, boolean enabled) {
    return call(() -> {
      String token = adminToken();
      Optional<Map<String, Object>> found = user(id, token);
      if (found.isEmpty()) {
        // S7b: disabling a missing user is done; enabling one is ACCOUNT_NOT_FOUND
        return enabled ? Result.failure(IdentityAccessErrors.accountNotFound()) : Result.success();
      }
      Map<String, Object> user = found.get();
      Map<String, Object> rep = new HashMap<>(user);
      rep.put("enabled", enabled);
      update(String.valueOf(user.get("id")), rep, token);
      return Result.success();
    });
  }

  @Override
  public Result<Void> deleteUser(UserAccountId id) {
    return call(() -> {
      String token = adminToken();
      Optional<Map<String, Object>> user = user(id, token);
      if (user.isEmpty()) {
        return Result.success();
      }
      try {
        http.delete()
            .uri("/admin/realms/{realm}/users/{id}", realm, String.valueOf(user.get().get("id")))
            .headers(h -> h.setBearerAuth(token))
            .retrieve()
            .toBodilessEntity();
      } catch (HttpClientErrorException.NotFound e) {
        // already gone: idempotent
      }
      return Result.success();
    });
  }

  @Override
  public Result<Void> revokeSessions(UserAccountId id) {
    return call(() -> {
      String token = adminToken();
      Optional<Map<String, Object>> user = user(id, token);
      if (user.isEmpty()) {
        return Result.success();
      }
      http.post()
          .uri(
              "/admin/realms/{realm}/users/{id}/logout",
              realm,
              String.valueOf(user.get().get("id")))
          .headers(h -> h.setBearerAuth(token))
          .retrieve()
          .toBodilessEntity();
      return Result.success();
    });
  }
}

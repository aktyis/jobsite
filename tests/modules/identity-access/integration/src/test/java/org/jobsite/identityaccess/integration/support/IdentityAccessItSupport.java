package org.jobsite.identityaccess.integration.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.awaitility.Awaitility;
import org.awaitility.core.ConditionFactory;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.identityaccess.application.command.VerifyActivationCodeCommand;
import org.jobsite.identityaccess.contracts.api.ContactLookup;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;
import org.jobsite.identityaccess.contracts.api.IdentityProvider;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Shared helpers of the BC-01 integration tests. The two concrete bases ({@link
 * IdentityAccessIntegrationTest} in stub security mode, {@link OidcIntegrationTest} in OIDC mode)
 * carry the {@code @SpringBootTest} configuration; both use the same singleton PostgreSQL
 * container, so every test works on its own fresh accounts (random email/mobile) and reads the
 * outbox above a high-water mark.
 */
public abstract class IdentityAccessItSupport {

  public static final String PASSWORD = "Passw0rd";
  public static final String CODE = TestPortsConfiguration.CODE;
  public static final String STUB_HEADER = "X-Stub-User";
  public static final String SCHEMA = "identity_access";

  @Autowired protected JdbcClient jdbc;
  @Autowired protected CommandBus commandBus;
  @Autowired protected QueryBus queryBus;
  @Autowired protected IdentityProvider identityProvider;
  @Autowired protected IdentityAdministration identityAdministration;
  @Autowired protected ContactLookup contactLookup;
  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper json;
  @Autowired protected MutableClock clock;
  @Autowired protected RecordingMessageSender sender;
  @Autowired protected PlatformTransactionManager transactions;

  protected static ConditionFactory await(Duration atMost) {
    return Awaitility.await().atMost(atMost).pollInterval(Duration.ofMillis(25));
  }

  // ---------------------------------------------------------------- unique test data

  /** Per-JVM counter, seeded once at random, so mobiles never repeat within a run (N-4). */
  private static final java.util.concurrent.atomic.AtomicInteger MOBILES =
      new java.util.concurrent.atomic.AtomicInteger(ThreadLocalRandom.current().nextInt(5_000_000));

  /** A fresh valid Palestinian mobile ({@code +97059} + 7 digits), unique within the run. */
  public static String newMobile() {
    return "+97059" + String.format("%07d", MOBILES.getAndIncrement() % 10_000_000);
  }

  protected static String newEmail() {
    return "it-" + UUID.randomUUID() + "@example.ps";
  }

  /** A fresh account's login data. */
  public record Login(UserAccountId id, String email, String mobile) {}

  // ---------------------------------------------------------------- provisioning

  protected Login givenPendingAccount(AccountType type, Role initialRole) {
    String email = newEmail();
    String mobile = newMobile();
    Result<UserAccountId> created =
        identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                type, initialRole, email, mobile, PASSWORD.toCharArray(), Language.AR));
    assertThat(created.isSuccess()).as("seed: create -> %s", describe(created)).isTrue();
    return new Login(created.value(), email, mobile);
  }

  protected Login givenActiveAccount(AccountType type, Role initialRole) {
    Login login = givenPendingAccount(type, initialRole);
    Result<Void> activated = commandBus.send(new VerifyActivationCodeCommand(login.mobile(), CODE));
    assertThat(activated.isSuccess()).as("seed: activate -> %s", describe(activated)).isTrue();
    return login;
  }

  protected Login givenActiveSeeker() {
    return givenActiveAccount(AccountType.SEEKER, Role.JOB_SEEKER);
  }

  // ---------------------------------------------------------------- REST

  protected MvcResult postJson(String path, Object body, String stubHeader) throws Exception {
    var request =
        post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    if (stubHeader != null) {
      request = request.header(STUB_HEADER, stubHeader);
    }
    return mvc.perform(request).andReturn();
  }

  /** POST /api/v1/sessions; returns the MVC result (status checked by the caller). */
  protected MvcResult logIn(String loginName, String password) throws Exception {
    return postJson("/api/v1/sessions", Map.of("loginName", loginName, "password", password), null);
  }

  protected Map<String, Object> body(MvcResult result) throws Exception {
    String text = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    return json.readValue(text, new TypeReference<Map<String, Object>>() {});
  }

  /** Logs in (expects 201) and returns the access token. */
  protected String accessToken(String loginName) throws Exception {
    MvcResult result = logIn(loginName, PASSWORD);
    assertThat(result.getResponse().getStatus())
        .as("login %s -> %s", loginName, result.getResponse().getContentAsString())
        .isEqualTo(201);
    return (String) body(result).get("accessToken");
  }

  /** The decoded (unverified) claims of a JWT. */
  protected Map<String, Object> claims(String jwt) throws Exception {
    String[] parts = jwt.split("\\.");
    assertThat(parts).as("JWT has 3 parts").hasSize(3);
    byte[] payload = Base64.getUrlDecoder().decode(parts[1]);
    return json.readValue(payload, new TypeReference<Map<String, Object>>() {});
  }

  // ---------------------------------------------------------------- DB

  protected long outboxHighWater() {
    return jdbc.sql("SELECT coalesce(max(position), 0) FROM identity_access.outbox")
        .query(Long.class)
        .single();
  }

  protected List<Map<String, Object>> outboxSince(long highWater, String eventType) {
    return jdbc.sql(
            "SELECT position, event_id, event_type, event_version, aggregate_type, aggregate_id,"
                + " correlation_id, causation_id, payload::text AS payload"
                + " FROM identity_access.outbox WHERE position > :p AND event_type = :t"
                + " ORDER BY position")
        .param("p", highWater)
        .param("t", eventType)
        .query()
        .listOfRows();
  }

  protected String status(UserAccountId id) {
    return jdbc.sql("SELECT status FROM identity_access.user_account WHERE user_account_id = :id")
        .param("id", id.value())
        .query(String.class)
        .single();
  }

  protected long count(String sql, Object... params) {
    var spec = jdbc.sql(sql);
    for (int i = 0; i < params.length; i++) {
      spec = spec.param(i + 1, params[i]);
    }
    return spec.query(Long.class).single();
  }

  protected static String describe(Result<?> r) {
    return r.isSuccess() ? "Success(" + r.value() + ")" : "Failure(" + r.error().code() + ")";
  }

  protected static void assertFailure(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected Failure(%s) but was %s", code, describe(r)).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }

  protected static void assertSuccess(Result<?> r) {
    assertThat(r.isSuccess()).as("expected Success but was %s", describe(r)).isTrue();
  }
}

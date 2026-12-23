package org.jobsite.identityaccess.integration;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.jobsite.identityaccess.integration.support.ExternalIdentityProviderContract;
import org.jobsite.identityaccess.integration.support.IdentityAccessTestApplication;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

/**
 * T-BC01-I11 (optional profile, tag {@code keycloak}, Q-BC01-P07): the port contract against the
 * {@code KeycloakExternalIdentityProvider} selected by {@code
 * jobsite.adapters.identity-provider=keycloak}, on a Testcontainers Keycloak with realm {@code
 * jobsite} imported from {@code keycloak/jobsite-realm.json} (confidential client {@code
 * jobsite-iam}, service account with realm-management user rights, brute-force detection off per
 * BC01-Q02), with its own {@code jobsite.identity-access.mfa-secret} for the TOTP secrets
 * (G-W1-BC01-I08-I11, code review S7c). Run with {@code ./gradlew
 * :tests-identity-access-integration:keycloakTest}.
 */
@Tag("keycloak")
@Tag("BC-01")
@SpringBootTest(
    classes = IdentityAccessTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.adapters.identity-provider=keycloak",
      "jobsite.identity-access.keycloak.realm=jobsite",
      "jobsite.identity-access.keycloak.client-id=jobsite-iam",
      "jobsite.identity-access.keycloak.client-secret=it-secret",
      // G-W1-BC01-I08-I11: a dedicated TOTP encryption secret, not derived from the client secret
      "jobsite.identity-access.mfa-secret=it-mfa-secret-0123456789abcdef",
      "jobsite.identity-access.public-base-url=http://localhost:8080",
      "jobsite.identity-access.bootstrap-admin.email=bootstrap-admin@jobsite.test",
      "jobsite.identity-access.bootstrap-admin.mobile=+970599999990"
    })
@ActiveProfiles("it")
@Timeout(value = 300, unit = TimeUnit.SECONDS)
class KeycloakIdentityProviderContractIT {

  @SuppressWarnings("resource") // stopped by Testcontainers' Ryuk at JVM exit
  static final GenericContainer<?> KEYCLOAK =
      new GenericContainer<>("quay.io/keycloak/keycloak:26.0")
          .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
          .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
          .withCopyFileToContainer(
              MountableFile.forClasspathResource("keycloak/jobsite-realm.json"),
              "/opt/keycloak/data/import/jobsite-realm.json")
          .withCommand("start-dev", "--import-realm")
          .withExposedPorts(8080)
          .waitingFor(Wait.forHttp("/realms/jobsite").forStatusCode(200))
          .withStartupTimeout(Duration.ofMinutes(4));

  @DynamicPropertySource
  static void keycloak(DynamicPropertyRegistry registry) {
    KEYCLOAK.start();
    registry.add(
        "jobsite.identity-access.keycloak.base-url",
        () -> "http://" + KEYCLOAK.getHost() + ":" + KEYCLOAK.getMappedPort(8080));
  }

  @Autowired ExternalIdentityProvider adapter;

  @Nested
  class Contract extends ExternalIdentityProviderContract {

    @Override
    protected ExternalIdentityProvider provider() {
      return adapter;
    }

    @Override
    protected Instant now() {
      return Instant.now();
    }

    @Override
    protected void nextTotpStep() {
      // wall time; the test realm allows code reuse within a step (otpPolicyCodeReusable)
    }

    @Override
    protected void prepareAccount(UserAccountId id, String email, String mobile) {
      // Keycloak keeps its own users; no local row is needed.
    }
  }
}

package org.jobsite.identityaccess.integration.support;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base of the BC-01 integration tests that need {@code jobsite.security.mode=oidc} (T-BC01-I10,
 * I12; Q-BC01-P03): bearer JWTs issued by {@code POST /api/v1/sessions} through the {@code
 * LocalExternalIdentityProvider}, accepted by the kernel resource server through the {@code
 * JwtDecoder} that IAM registers for the module signing key; the IAM {@code
 * AuthenticatedRequestRefiner} is active.
 */
@SpringBootTest(
    classes = IdentityAccessTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=oidc",
      "jobsite.adapters.identity-provider=stub",
      "jobsite.identity-access.public-base-url=http://localhost:8080",
      "jobsite.identity-access.bootstrap-admin.email=bootstrap-admin@jobsite.test",
      "jobsite.identity-access.bootstrap-admin.mobile=+970599999990",
      "jobsite.messaging.relay-poll-interval=50ms",
      "jobsite.messaging.inbox-poll-interval=50ms"
    })
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Tag("BC-01")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
public abstract class OidcIntegrationTest extends IdentityAccessItSupport {}

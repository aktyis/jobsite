package org.jobsite.identityaccess.integration.support;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base of the BC-01 integration tests in stub security mode (Foundations §10.5): one shared
 * application context ({@link IdentityAccessTestApplication}, profile {@code it}, {@code
 * X-Stub-User} header, IdP adapter {@code stub} = {@code LocalExternalIdentityProvider}), Flyway
 * per module schema on the singleton PostgreSQL container, MockMvc with the real filter chain.
 */
@SpringBootTest(
    classes = IdentityAccessTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "jobsite.security.mode=stub",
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
public abstract class IdentityAccessIntegrationTest extends IdentityAccessItSupport {}

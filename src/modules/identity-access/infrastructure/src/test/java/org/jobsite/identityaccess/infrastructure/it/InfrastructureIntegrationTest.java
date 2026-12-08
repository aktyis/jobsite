package org.jobsite.identityaccess.infrastructure.it;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base of the builder-owned infrastructure ITs: one shared context, a pool large enough for the
 * concurrency tests (each failure path needs a second connection for the independent unit, S8).
 */
@SpringBootTest(
    classes = InfrastructureTestApplication.class,
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
      "spring.datasource.hikari.maximum-pool-size=48",
      "jobsite.security.mode=stub",
      "jobsite.adapters.identity-provider=stub",
      "jobsite.identity-access.public-base-url=http://localhost:8080",
      "jobsite.identity-access.bootstrap-admin.email=bootstrap-admin@jobsite.test",
      "jobsite.identity-access.bootstrap-admin.mobile=+970599999990",
      "jobsite.identity-access.access-log-retention-cron=-",
      "jobsite.identity-access.purge-interval=1h"
    })
@ActiveProfiles("it")
abstract class InfrastructureIntegrationTest {}

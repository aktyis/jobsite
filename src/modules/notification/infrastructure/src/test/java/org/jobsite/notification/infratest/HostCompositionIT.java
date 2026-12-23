package org.jobsite.notification.infratest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.notification.application.process.DeletionSnapshotSweeper;
import org.jobsite.notification.application.process.DeliveryWorker;
import org.jobsite.notification.application.process.DigestScheduler;
import org.jobsite.notification.domain.model.ChannelPolicy;
import org.jobsite.notification.domain.port.NotificationGateway;
import org.jobsite.notification.infrastructure.adapter.GuardedNotificationGateway;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/** BC-15 in a context of its own: no bean cycle, no bus call at startup, schema migrated. */
@SpringBootTest(
    classes = InfraTestApplication.class,
    properties = {
      "spring.jpa.open-in-view=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "jobsite.security.mode=stub",
      "jobsite.notification.delivery.enabled=false",
      "jobsite.notification.digest.enabled=false",
      "jobsite.notification.sweeper.enabled=false"
    })
@ActiveProfiles("it")
@Tag("BC-15")
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class HostCompositionIT {

  @Autowired JdbcClient jdbc;
  @Autowired List<HandlerSet> handlerSets;
  @Autowired ChannelPolicy policy;
  @Autowired NotificationGateway gateway;
  @Autowired DeliveryWorker deliveryWorker;
  @Autowired DigestScheduler digestScheduler;
  @Autowired DeletionSnapshotSweeper sweeper;

  @Test
  void schemaIsMigratedAndTemplatesAreSeeded() {
    assertThat(
            jdbc.sql(
                    "SELECT count(*) FROM information_schema.tables WHERE table_schema ="
                        + " 'notification'")
                .query(Long.class)
                .single())
        .isGreaterThanOrEqualTo(5L);
    assertThat(
            jdbc.sql("SELECT count(*) FROM notification.notification_template")
                .query(Long.class)
                .single())
        .isEqualTo(98L);
  }

  @Test
  void handlersPolicyAndGatewayAreWired() {
    assertThat(handlerSets).isNotEmpty();
    assertThat(policy).isNotNull();
    assertThat(gateway).isInstanceOf(GuardedNotificationGateway.class);
  }

  @Test
  void idleProcessesDoNothing() {
    deliveryWorker.runOnce();
    digestScheduler.runOnce();
    sweeper.runOnce();
  }
}

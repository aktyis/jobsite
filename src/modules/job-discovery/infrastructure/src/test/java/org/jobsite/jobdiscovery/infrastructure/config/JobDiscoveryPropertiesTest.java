package org.jobsite.jobdiscovery.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class JobDiscoveryPropertiesTest {

  @Test
  void defaultsFollowTheSlicePlan() {
    var p = new JobDiscoveryProperties(null, null, null, null, null, null, null);
    assertThat(p.matching().timeout()).isEqualTo(Duration.parse("PT0.8S"));
    assertThat(p.queryUnderstanding().timeout()).isEqualTo(Duration.parse("PT0.5S"));
    assertThat(p.search().topN()).isEqualTo(200);
    assertThat(p.search().maxPageSize()).isEqualTo(50);
    assertThat(p.filterCache().ttl()).isEqualTo(Duration.ofMinutes(15));
    assertThat(p.alerts().maxPerJob()).isEqualTo(1000);
    assertThat(p.opensearch().initFatal()).isFalse();
    assertThat(p.opensearch().searchTimeout()).isEqualTo(Duration.ofSeconds(3));
    assertThat(p.indexReconciler().enabled()).isTrue();
    assertThat(p.indexReconciler().interval()).isEqualTo(Duration.ofMinutes(10));
  }

  @Test
  void givenValuesWin() {
    var p =
        new JobDiscoveryProperties(
            new JobDiscoveryProperties.Search(10, 5),
            new JobDiscoveryProperties.FilterCache(Duration.ofSeconds(3)),
            new JobDiscoveryProperties.Alerts(7),
            new JobDiscoveryProperties.Budget(Duration.ofSeconds(1)),
            new JobDiscoveryProperties.Budget(Duration.ofSeconds(2)),
            new JobDiscoveryProperties.OpenSearch(
                true, Duration.ofSeconds(4), Duration.ofSeconds(2)),
            new JobDiscoveryProperties.Reconciler(false, Duration.ofSeconds(9)));
    assertThat(p.matching().timeout()).isEqualTo(Duration.ofSeconds(1));
    assertThat(p.queryUnderstanding().timeout()).isEqualTo(Duration.ofSeconds(2));
    assertThat(p.search().topN()).isEqualTo(10);
    assertThat(p.search().maxPageSize()).isEqualTo(5);
    assertThat(p.filterCache().ttl()).isEqualTo(Duration.ofSeconds(3));
    assertThat(p.alerts().maxPerJob()).isEqualTo(7);
    assertThat(p.opensearch().initFatal()).isTrue();
    assertThat(p.opensearch().requestTimeout()).isEqualTo(Duration.ofSeconds(4));
    assertThat(p.opensearch().searchTimeout()).isEqualTo(Duration.ofSeconds(2));
    assertThat(p.indexReconciler().enabled()).isFalse();
    assertThat(p.indexReconciler().interval()).isEqualTo(Duration.ofSeconds(9));
  }

  @Test
  void nestedNullsAreDefaulted() {
    assertThat(new JobDiscoveryProperties.Budget(null).timeout()).isPositive();
    assertThat(new JobDiscoveryProperties.Search(null, null).topN()).isEqualTo(200);
    assertThat(new JobDiscoveryProperties.OpenSearch(null, null, null).requestTimeout())
        .isEqualTo(Duration.ofSeconds(10));
    assertThat(new JobDiscoveryProperties.Reconciler(null, null).enabled()).isTrue();
  }
}

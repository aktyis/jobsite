package org.jobsite.buildingblocks.testing;

import org.opensearch.testcontainers.OpensearchContainer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;

/**
 * The singleton OpenSearch container (Foundations §5.9, §10.5; BC-12). Use
 * {@code @ImportTestcontainers(OpenSearchTestContainer.class)}; it sets {@code
 * jobsite.opensearch.url}.
 */
public final class OpenSearchTestContainer {

  /** {@code opensearchproject/opensearch:2}, security plugin disabled (as in docker-compose). */
  @Container
  public static final OpensearchContainer<?> OPENSEARCH =
      new OpensearchContainer<>(DockerImageName.parse("opensearchproject/opensearch:2.19.1"));

  private OpenSearchTestContainer() {}

  @DynamicPropertySource
  static void opensearchProperties(DynamicPropertyRegistry registry) {
    registry.add("jobsite.opensearch.url", OPENSEARCH::getHttpHostAddress);
  }
}

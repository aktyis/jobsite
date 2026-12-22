plugins { id("jobsite.infrastructure") }

dependencies {
  // Inbox replay endpoint, messaging health indicator and dead-letter gauge (Foundations §6.3
  // item 8, §7.5). Catalog entry; already on the host's classpath.
  implementation(libs.spring.boot.starter.actuator)

  // Builder tests against PostgreSQL (inbox retention, questions.md §M G1-RET): Testcontainers,
  // the PostgreSQL driver and MutableClock come with the shared test fixtures.
  testImplementation(project(":building-blocks-testing"))
}

dependencies {
  // K-47 nested ask under Spring Boot's JpaTransactionManager (HibernateJpaDialect, no savepoints),
  // as in the host: NestedQueryTransactionManagersIT. Test-only; the kernel itself stays JDBC.
  testImplementation(libs.spring.boot.starter.data.jpa)
}

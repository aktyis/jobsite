plugins { id("jobsite.infrastructure") }

dependencies {
  // Inbox replay endpoint, messaging health indicator and dead-letter gauge (Foundations §6.3
  // item 8, §7.5). Catalog entry; already on the host's classpath.
  implementation(libs.spring.boot.starter.actuator)
}

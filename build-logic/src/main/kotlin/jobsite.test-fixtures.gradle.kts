// building-blocks-testing: test fixtures shared by every test suite (Foundations §5.9).
plugins { id("jobsite.java-base") }

dependencies {
  "api"(project(":building-blocks-kernel"))
  "api"(project(":building-blocks-application"))
  "api"(project(":building-blocks-infrastructure"))
  "api"(platform(lib("testcontainers-bom")))
  "api"(platform(lib("junit-bom")))
  "api"(lib("junit-jupiter"))
  "api"(lib("assertj"))
  "api"(lib("spring-boot-starter-test"))
  "api"(lib("spring-boot-testcontainers"))
  "api"(lib("testcontainers-junit"))
  "api"(lib("testcontainers-postgresql"))
  "api"(lib("opensearch-testcontainers"))
  "runtimeOnly"(lib("postgresql"))
}

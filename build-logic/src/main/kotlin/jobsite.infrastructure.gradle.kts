// <m>-infrastructure and building-blocks-infrastructure: Spring, JPA, JDBC, Flyway (Foundations §1.2, R6).
plugins { id("jobsite.java-base") }

dependencies {
  if (name == "building-blocks-infrastructure") {
    "api"(project(":building-blocks-kernel"))
    "api"(project(":building-blocks-application"))
    "api"(lib("spring-boot-starter-jdbc"))
    "api"(lib("spring-boot-starter-json"))
    "api"(lib("spring-boot-starter-web"))
    "api"(lib("spring-boot-starter-security"))
    "implementation"(lib("spring-boot-starter-oauth2-resource-server"))
    "implementation"(lib("jackson-datatype-jsr310"))
    "implementation"(lib("flyway-core"))
    "implementation"(lib("flyway-postgresql"))
  } else {
    val m = moduleFolder("infrastructure")
    "api"(project(":$m-application"))
    "api"(project(":$m-domain"))
    "api"(project(":$m-contracts"))
    "api"(project(":building-blocks-kernel"))
    "api"(project(":building-blocks-application"))
    "api"(project(":building-blocks-infrastructure"))
    "api"(lib("spring-boot-starter-data-jpa"))
    "implementation"(lib("flyway-core"))
    "implementation"(lib("flyway-postgresql"))
    "runtimeOnly"(lib("postgresql"))
  }
  "testImplementation"(lib("spring-boot-starter-test"))
}

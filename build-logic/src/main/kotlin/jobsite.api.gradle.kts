// <m>-api: REST controllers + DTOs (Foundations §1.2, R4, R5, R17).
plugins { id("jobsite.java-base") }

val m = moduleFolder("api")

dependencies {
  "api"(project(":$m-application"))
  "api"(project(":$m-domain"))
  "api"(project(":$m-contracts"))
  "api"(project(":building-blocks-kernel"))
  "api"(project(":building-blocks-application"))
  "api"(project(":building-blocks-infrastructure"))
  "api"(lib("spring-boot-starter-web"))
  "api"(lib("spring-boot-starter-validation"))
  "api"(lib("spring-boot-starter-security"))
  "testImplementation"(lib("spring-boot-starter-test"))
  "testImplementation"(lib("spring-security-test"))
}

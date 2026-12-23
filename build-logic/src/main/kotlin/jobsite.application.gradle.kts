// <m>-application: framework-free (Foundations §1.2, R2).
// Other modules' contracts are added in the module's own build file: implementation(project(":<other>-contracts")).
plugins { id("jobsite.java-base") }

val m = moduleFolder("application")

dependencies {
  "api"(project(":$m-domain"))
  "api"(project(":$m-contracts"))
  "api"(project(":building-blocks-kernel"))
  "api"(project(":building-blocks-application"))
}

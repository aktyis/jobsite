plugins { id("jobsite.domain") }

dependencies {
  // T-BC11-U55 inspects the frozen contract events (tests only; production code never imports them).
  testImplementation(project(":matching-contracts"))
}

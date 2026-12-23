plugins { id("jobsite.application") }

dependencies {
  // #45 UserAccountActivated (BC-01), #36 TaxonomyUpdated (BC-02), #10/#11 ResumeParsed /
  // ResumeParsingFailed (BC-09) in (package §8.2; R10: application.subscriber only).
  implementation(project(":identity-access-contracts"))
  implementation(project(":taxonomy-contracts"))
  implementation(project(":cv-job-analysis-contracts"))
}

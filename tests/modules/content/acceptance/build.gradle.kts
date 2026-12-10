plugins { id("jobsite.locked-tests") }

dependencies {
  // OwaspRichTextSanitizer (infrastructure, pure, no I/O) is used directly as the RichTextSanitizer
  // of the acceptance harness (slice plan rule 11, Q-BC06-PL-04/05), so AC-BC06-07 runs on the real
  // allow-list instead of a double.
  testImplementation(project(":content-infrastructure"))
}

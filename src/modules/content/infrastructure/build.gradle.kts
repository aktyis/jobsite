plugins { id("jobsite.infrastructure") }

dependencies {
  // OwaspRichTextSanitizer (INV-06) and CaffeineContentCache (Q-BC06-PL-04/17).
  implementation(libs.owasp.html.sanitizer)
  implementation(libs.caffeine)
}

package org.jobsite.content.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** INV-06: the allow-list sanitizer. */
@Tag("BC-06")
class OwaspRichTextSanitizerTest {

  private final OwaspRichTextSanitizer sanitizer =
      new OwaspRichTextSanitizer(Set.of("www.youtube.com", "www.youtube-nocookie.com"));

  private static int count(String haystack, String needle) {
    int n = 0;
    for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + 1)) {
      n++;
    }
    return n;
  }

  @Test
  void keepsAllowedFormatting() {
    String out =
        sanitizer.sanitize(
            "<h2>T</h2><p><strong>b</strong> <em>i</em></p><ul><li>x</li></ul>"
                + "<a href=\"https://example.org/x\">l</a><img src=\"https://cdn.example/a.png\" alt=\"A\">");
    assertThat(out)
        .contains("<h2>T</h2>", "<strong>b</strong>", "<em>i</em>", "<li>x</li>")
        .contains("href=\"https://example.org/x\"")
        .contains("src=\"https://cdn.example/a.png\"", "alt=\"A\"");
  }

  @Test
  void stripsScriptsAndStyles() {
    String out =
        sanitizer.sanitize(
            "<p>Hi</p><script>alert(1)</script><style>p{color:red}</style><SCRIPT SRC=x></SCRIPT>");
    assertThat(out).isEqualTo("<p>Hi</p>");
  }

  @Test
  void stripsEventHandlers() {
    String out =
        sanitizer.sanitize(
            "<p onclick=\"evil()\" ONMOUSEOVER=\"evil()\">x</p>"
                + "<img src=\"https://cdn.example/a.png\" onerror=\"evil()\">"
                + "<a href=\"https://example.org\" onfocus=\"evil()\">l</a>");
    assertThat(out.toLowerCase(java.util.Locale.ROOT))
        .doesNotContain("onclick", "onmouseover", "onerror", "onfocus", "evil");
    assertThat(out).contains("<p>x</p>", "href=\"https://example.org\"");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "<a href=\"javascript:alert(1)\">l</a>",
        "<a href=\"JaVaScRiPt:alert(1)\">l</a>",
        "<a href=\" javascript:alert(1)\">l</a>",
        "<a href=\"&#106;avascript:alert(1)\">l</a>",
        "<a href=\"&#x6A;&#x61;vascript:alert(1)\">l</a>",
        "<a href=\"java&#x09;script:alert(1)\">l</a>",
        "<a href=\"java\tscript:alert(1)\">l</a>",
        "<img src=\"javascript:alert(1)\">",
        "<a href=\"vbscript:msgbox(1)\">l</a>",
        "<a href=\"data:text/html;base64,PHNjcmlwdD4=\">l</a>"
      })
  void dropsScriptUrlsInAnySpelling(String html) {
    String out = sanitizer.sanitize(html).toLowerCase(java.util.Locale.ROOT);
    assertThat(out).doesNotContain("javascript", "vbscript", "data:", "href=", "src=");
  }

  @Test
  void dropsEmbedObjectAndParam() {
    String out =
        sanitizer.sanitize(
            "<p>a</p><embed src=\"https://www.youtube.com/v/x\"><object data=\"https://www.youtube.com/v/x\">"
                + "<param name=\"movie\" value=\"x\"></object>");
    assertThat(out.toLowerCase(java.util.Locale.ROOT))
        .doesNotContain("<embed", "<object", "<param");
    assertThat(out).contains("<p>a</p>");
  }

  @Test
  void keepsAllowListedIframe() {
    String out =
        sanitizer.sanitize(
            "<iframe src=\"https://www.youtube.com/embed/abc\" onload=\"x()\"></iframe>");
    assertThat(count(out, "<iframe")).isEqualTo(1);
    assertThat(out).contains("src=\"https://www.youtube.com/embed/abc\"").doesNotContain("onload");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://www.youtube.com.evil.example/embed/abc",
        "https://evilwww.youtube.com/embed/abc",
        "https://youtube.com/embed/abc",
        "https://www.youtube.com@evil.example/embed/abc",
        "https://user@www.youtube.com/embed/abc",
        "http://www.youtube.com/embed/abc",
        "https://www.youtube.com:8443/embed/abc",
        "https://evil.example/?u=https://www.youtube.com/",
        "javascript:alert(1)"
      })
  void dropsIframeWithRejectedSrcEntirely(String src) {
    String out = sanitizer.sanitize("<p>x</p><iframe src=\"" + src + "\"></iframe>");
    assertThat(out).doesNotContain("<iframe").contains("<p>x</p>");
  }

  @Test
  void dropsIframeWithoutSrcAndKeepsOnlyTheAllowedOneOfTwo() {
    assertThat(sanitizer.sanitize("<iframe></iframe>")).doesNotContain("<iframe");
    String out =
        sanitizer.sanitize(
            "<iframe src=\"https://www.youtube-nocookie.com/embed/a\"></iframe>"
                + "<iframe src=\"https://evil.example/embed/b\"></iframe>");
    assertThat(count(out, "<iframe")).isEqualTo(1);
    assertThat(out).contains("youtube-nocookie.com").doesNotContain("evil.example");
  }

  @Test
  void nullIsEmpty() {
    assertThat(sanitizer.sanitize(null)).isEmpty();
  }
}

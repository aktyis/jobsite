package org.jobsite.content.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.MediaItem;
import org.jobsite.content.domain.model.MediaType;
import org.jobsite.content.domain.service.ArticleUrlResolverAccess;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review S-2 (caption URLs) and N-9 (slug encoding). */
@Tag("BC-06")
class MediaAndUrlTest {

  private final AccessibleMediaPolicy policy = new AccessibleMediaPolicy(Set.of());
  private static final URI VIDEO = URI.create("https://cdn.example/v.mp4");

  @Test
  void javascriptCaptionsUrlIsDroppedAndTheVideoBecomesAPlaceholder() {
    List<MediaItem> out =
        policy.filter(
            List.of(
                new MediaItem(
                    MediaType.VIDEO, VIDEO, "v", URI.create("javascript:alert(1)"), null)));
    assertThat(out)
        .singleElement()
        .satisfies(m -> {
          assertThat(m.type()).isEqualTo(MediaType.PLACEHOLDER);
          assertThat(m.url()).isNull();
          assertThat(m.captionsUrl()).isNull();
        });
  }

  @Test
  void javascriptCaptionsUrlWithTranscriptKeepsTheVideoWithoutCaptions() {
    List<MediaItem> out =
        policy.filter(
            List.of(
                new MediaItem(
                    MediaType.VIDEO, VIDEO, "v", URI.create("javascript:alert(1)"), "text")));
    assertThat(out)
        .singleElement()
        .satisfies(m -> {
          assertThat(m.type()).isEqualTo(MediaType.VIDEO);
          assertThat(m.url()).isEqualTo(VIDEO);
          assertThat(m.captionsUrl()).isNull();
          assertThat(m.transcript()).isEqualTo("text");
          assertThat(m.altText()).isEqualTo("v");
        });
  }

  @Test
  void webCaptionsUrlIsKept() {
    URI vtt = URI.create("https://cdn.example/v.vtt");
    assertThat(policy.filter(List.of(new MediaItem(MediaType.VIDEO, VIDEO, "v", vtt, null))))
        .singleElement()
        .satisfies(m -> assertThat(m.captionsUrl()).isEqualTo(vtt));
  }

  @Test
  void articleUrlsEncodeTheSlug() {
    URI base = URI.create("https://jobsite.example/");
    assertThat(ArticleUrlResolverAccess.url(base, Language.AR, "help", "a b/c?"))
        .hasToString("https://jobsite.example/ar/help/a%20b%2Fc%3F");
    assertThat(
            ArticleUrlResolverAccess.url(
                URI.create("https://x.example"), Language.EN, "news", "s-1"))
        .hasToString("https://x.example/en/news/s-1");
  }
}

package org.jobsite.content.domain.policy;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jobsite.content.domain.model.MediaItem;

/**
 * INV-05: a video is exposed only with captions or a transcript, otherwise it becomes a PLACEHOLDER
 * (url null, alt text kept). An EMBED is kept only for an allow-listed host (INV-06). Images and
 * videos need an http(s) URL; anything else is dropped.
 */
public final class AccessibleMediaPolicy {

  private final EmbedHostPolicy embeds;

  public AccessibleMediaPolicy(Set<String> embedAllowedHosts) {
    this.embeds = new EmbedHostPolicy(embedAllowedHosts);
  }

  public List<MediaItem> filter(List<MediaItem> media) {
    List<MediaItem> out = new ArrayList<>();
    if (media == null) {
      return out;
    }
    for (MediaItem m : media) {
      switch (m.type()) {
        case IMAGE -> {
          if (isWebUrl(m.url())) {
            out.add(m);
          }
        }
        case EMBED -> {
          if (embeds.allows(m.url())) {
            out.add(m);
          }
        }
        case VIDEO -> {
          if (isWebUrl(m.url())) {
            out.add(accessible(m) ? m : MediaItem.placeholder(m.altText()));
          }
        }
        case PLACEHOLDER -> out.add(MediaItem.placeholder(m.altText()));
      }
    }
    return out;
  }

  /** A video with captions or a non-blank transcript. */
  public static boolean accessible(MediaItem video) {
    return video.captionsUrl() != null
        || (video.transcript() != null && !video.transcript().isBlank());
  }

  static boolean isWebUrl(URI url) {
    if (url == null || url.getScheme() == null || url.getHost() == null) {
      return false;
    }
    String scheme = url.getScheme();
    return "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
  }
}

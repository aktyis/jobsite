package org.jobsite.content.domain.policy;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * INV-06: an embed URL is allowed only with scheme https, no user info, the default port and a host
 * exactly equal to an allow-listed host (no suffix, prefix or look-alike match).
 */
public final class EmbedHostPolicy {

  private final Set<String> allowedHosts;

  public EmbedHostPolicy(Set<String> allowedHosts) {
    this.allowedHosts =
        allowedHosts == null
            ? Set.of()
            : allowedHosts.stream()
                .filter(h -> h != null && !h.isBlank())
                .map(h -> h.strip().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
  }

  public boolean allows(String url) {
    if (url == null || url.isBlank()) {
      return false;
    }
    try {
      return allows(new URI(url.strip()));
    } catch (URISyntaxException e) {
      return false;
    }
  }

  public boolean allows(URI url) {
    if (url == null || !url.isAbsolute() || url.isOpaque()) {
      return false;
    }
    String scheme = url.getScheme();
    String host = url.getHost();
    return "https".equalsIgnoreCase(scheme)
        && url.getRawUserInfo() == null
        && (url.getPort() == -1 || url.getPort() == 443)
        && host != null
        && allowedHosts.contains(host.toLowerCase(Locale.ROOT));
  }
}

package org.jobsite.notification.domain.policy;

import java.util.Set;
import org.jobsite.notification.domain.model.TemplateKey;

/** The placeholders a template key may use (no personal names, G-XQ-09). */
public final class TemplateCatalogSpec {

  public static final TemplateKey DIGEST = new TemplateKey("digest");

  private static final Set<String> DIGEST_PARAMS = Set.of("unsubscribeUrl", "items");

  private TemplateCatalogSpec() {}

  /** The allowed placeholders of a key; empty for an unknown key. */
  public static Set<String> allowedParams(TemplateKey key) {
    if (DIGEST.equals(key)) {
      return DIGEST_PARAMS;
    }
    return NotificationCatalog.byTemplateKey(key).map(e -> Set.copyOf(e.params())).orElse(Set.of());
  }

  /** Whether the key is a catalog key or the digest key. */
  public static boolean isKnown(TemplateKey key) {
    return DIGEST.equals(key) || NotificationCatalog.byTemplateKey(key).isPresent();
  }
}

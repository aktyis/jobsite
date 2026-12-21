package org.jobsite.content.domain.policy;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * INV-02: the requested language if available, otherwise the other version (the client labels it
 * with {@code language} and {@code availableLanguages}).
 */
public final class LanguageFallbackPolicy {

  private LanguageFallbackPolicy() {}

  /** The language to serve: {@code requested} if available, else another available one. */
  public static Language choose(Language requested, Set<Language> available) {
    Objects.requireNonNull(requested, "requested");
    if (available == null || available.isEmpty() || available.contains(requested)) {
      return requested;
    }
    return order(requested).stream().filter(available::contains).findFirst().orElse(requested);
  }

  /** The order in which language versions are tried: the requested one first. */
  public static List<Language> order(Language requested) {
    Objects.requireNonNull(requested, "requested");
    List<Language> order = new ArrayList<>();
    order.add(requested);
    for (Language l : Language.values()) {
      if (l != requested) {
        order.add(l);
      }
    }
    return List.copyOf(order);
  }
}

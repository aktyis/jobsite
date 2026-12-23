package org.jobsite.taxonomy.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * A reference item addressed across lists: {@code "<listKey>:<code>"} (BC-02 §5.5), the code used
 * in proposals, releases and #36.
 *
 * @param key the list
 * @param code the item code within the list
 */
public record ReferenceItemRef(ReferenceListKey key, ReferenceCode code) {

  public ReferenceItemRef {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(code, "code");
  }

  /** Parses {@code "<listKey>:<code>"}; empty if the key is unknown or the code invalid. */
  public static Optional<ReferenceItemRef> parse(String changeCode) {
    if (changeCode == null) {
      return Optional.empty();
    }
    int colon = changeCode.indexOf(':');
    if (colon <= 0) {
      return Optional.empty();
    }
    Optional<ReferenceListKey> key = ReferenceListKey.parse(changeCode.substring(0, colon));
    var code = ReferenceCode.of(changeCode.substring(colon + 1));
    if (key.isEmpty() || code.isFailure()) {
      return Optional.empty();
    }
    return Optional.of(new ReferenceItemRef(key.get(), code.value()));
  }

  /** {@code "<listKey>:<code>"}. */
  public String changeCode() {
    return ItemCodes.referenceItemCode(key, code);
  }
}

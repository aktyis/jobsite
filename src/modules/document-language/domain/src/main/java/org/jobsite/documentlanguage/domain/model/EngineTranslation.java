package org.jobsite.documentlanguage.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * What a machine translation engine returned (package §5.1); the Phase 1 stub returns {@code (text,
 * false)}.
 *
 * @param text the engine's text
 * @param translated whether {@code text} is a real translation
 */
public record EngineTranslation(String text, boolean translated) implements ValueObject {

  public EngineTranslation {
    Objects.requireNonNull(text, "text");
  }
}

package org.jobsite.matching.domain.service;

import java.util.Comparator;
import org.jobsite.buildingblocks.domain.TypedId;

/** Deterministic id order: the text order of the UUID, which equals the database order. */
final class Ids {

  private Ids() {}

  static <T extends TypedId> Comparator<T> ascending() {
    return Comparator.comparing(id -> id.value().toString());
  }
}

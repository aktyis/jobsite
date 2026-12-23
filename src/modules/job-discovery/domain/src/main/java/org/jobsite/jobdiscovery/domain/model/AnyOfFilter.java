package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** Matches when any of the filters matches. */
public record AnyOfFilter(List<IndexFilter> any) implements IndexFilter {

  public AnyOfFilter {
    any = List.copyOf(any);
  }
}

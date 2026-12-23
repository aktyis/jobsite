package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** Matches when the field holds any of the codes; scored with {@code boost}. */
public record CodeClause(String field, List<String> codes, double boost) implements ShouldClause {

  public CodeClause {
    codes = List.copyOf(codes);
  }
}

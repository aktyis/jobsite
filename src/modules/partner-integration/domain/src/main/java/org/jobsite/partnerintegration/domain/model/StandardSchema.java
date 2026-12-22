package org.jobsite.partnerintegration.domain.model;

import java.util.List;
import java.util.Optional;

/** The standard job schema as BC-08 sees it (package §5.1). */
public record StandardSchema(List<StandardFieldSpec> fields) {
  public StandardSchema {
    fields = List.copyOf(fields);
  }

  public Optional<StandardFieldSpec> spec(StandardField field) {
    return fields.stream().filter(s -> s.field() == field).findFirst();
  }
}

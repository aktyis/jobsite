package org.jobsite.jobdiscovery.infrastructure.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.jobdiscovery.domain.model.AnyOfFilter;
import org.jobsite.jobdiscovery.domain.model.CodeClause;
import org.jobsite.jobdiscovery.domain.model.IndexFilter;
import org.jobsite.jobdiscovery.domain.model.IndexQuerySpec;
import org.jobsite.jobdiscovery.domain.model.RangeFilter;
import org.jobsite.jobdiscovery.domain.model.ShouldClause;
import org.jobsite.jobdiscovery.domain.model.TermsFilter;
import org.jobsite.jobdiscovery.domain.model.TextClause;

/**
 * Translates the neutral {@link IndexQuerySpec} into the OpenSearch query DSL, one to one: filters
 * are {@code bool.filter}, should-clauses are boosted and at least one must match when present. The
 * same translation serves the listing search and the stored percolator queries.
 */
final class QuerySpecTranslator {

  private static final List<String> TEXT_FIELDS =
      List.of("title", "title.ar", "summary", "summary.ar");

  private final ObjectMapper mapper;

  QuerySpecTranslator(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  ObjectNode query(IndexQuerySpec spec) {
    ObjectNode bool = mapper.createObjectNode();
    ArrayNode filter = bool.putArray("filter");
    spec.filters().forEach(f -> filter.add(filter(f)));
    if (!spec.should().isEmpty()) {
      ArrayNode should = bool.putArray("should");
      spec.should().forEach(s -> should.add(should(s)));
      bool.put("minimum_should_match", 1);
    }
    ObjectNode q = mapper.createObjectNode();
    q.set("bool", bool);
    return q;
  }

  private ObjectNode filter(IndexFilter f) {
    ObjectNode n = mapper.createObjectNode();
    switch (f) {
      case TermsFilter t -> {
        ObjectNode terms = n.putObject("terms");
        ArrayNode values = terms.putArray(t.field());
        t.values().forEach(values::add);
      }
      case RangeFilter r -> {
        ObjectNode bounds = n.putObject("range").putObject(r.field());
        bound(bounds, "gte", r.gte());
        bound(bounds, "lte", r.lte());
      }
      case AnyOfFilter a -> {
        ObjectNode bool = n.putObject("bool");
        ArrayNode should = bool.putArray("should");
        a.any().forEach(x -> should.add(filter(x)));
        bool.put("minimum_should_match", 1);
      }
    }
    return n;
  }

  private ObjectNode should(ShouldClause s) {
    ObjectNode n = mapper.createObjectNode();
    switch (s) {
      case TextClause t -> {
        ObjectNode m = n.putObject("multi_match");
        m.put("query", t.text());
        ArrayNode fields = m.putArray("fields");
        TEXT_FIELDS.forEach(fields::add);
        m.put("operator", "and");
        m.put("boost", t.boost());
      }
      case CodeClause c -> {
        ObjectNode terms = n.putObject("terms");
        ArrayNode values = terms.putArray(c.field());
        c.codes().forEach(values::add);
        terms.put("boost", c.boost());
      }
    }
    return n;
  }

  private static void bound(ObjectNode into, String name, Object value) {
    switch (value) {
      case null -> {}
      case BigDecimal b -> into.put(name, b);
      case Integer i -> into.put(name, i);
      case Long l -> into.put(name, l);
      case LocalDate d -> into.put(name, d.toString());
      case Instant i -> into.put(name, ListingJson.iso(i));
      default -> throw new IllegalArgumentException("unsupported range bound " + value.getClass());
    }
  }
}

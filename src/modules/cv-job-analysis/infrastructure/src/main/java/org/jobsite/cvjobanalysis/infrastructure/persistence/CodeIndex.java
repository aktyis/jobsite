package org.jobsite.cvjobanalysis.infrastructure.persistence;

import static org.jobsite.cvjobanalysis.infrastructure.persistence.Sql.T;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Shared SQL of the two code index tables (rewritten on every save, queried by re-normalization).
 */
final class CodeIndex {

  /** Codes per statement: two bind parameters each, far below the 65 535 limit of PostgreSQL. */
  static final int CHUNK = 500;

  private CodeIndex() {}

  static void rewrite(
      JdbcClient jdbc, String table, String keyColumn, UUID key, Set<TaxonomyCodeRef> codes) {
    jdbc.sql("DELETE FROM " + T + table + " WHERE " + keyColumn + " = :k").param("k", key).update();
    for (TaxonomyCodeRef c : codes) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + table
                  + " ("
                  + keyColumn
                  + ", item_type, code) VALUES (:k, :t, :c) ON CONFLICT DO NOTHING")
          .param("k", key)
          .param("t", c.itemType().name())
          .param("c", c.code())
          .update();
    }
  }

  static List<UUID> findUsing(
      JdbcClient jdbc, String table, String keyColumn, Set<TaxonomyCodeRef> codes) {
    if (codes.isEmpty()) {
      return List.of();
    }
    List<TaxonomyCodeRef> all = List.copyOf(codes);
    java.util.Set<UUID> found = new java.util.TreeSet<>();
    for (int from = 0; from < all.size(); from += CHUNK) {
      found.addAll(
          findChunk(jdbc, table, keyColumn, all.subList(from, Math.min(all.size(), from + CHUNK))));
    }
    return List.copyOf(found);
  }

  private static List<UUID> findChunk(
      JdbcClient jdbc, String table, String keyColumn, List<TaxonomyCodeRef> list) {
    List<UUID> out = new ArrayList<>();
    StringBuilder sql =
        new StringBuilder("SELECT DISTINCT " + keyColumn + " FROM " + T + table + " WHERE ");
    for (int n = 0; n < list.size(); n++) {
      if (n > 0) {
        sql.append(" OR ");
      }
      sql.append("(item_type = :t").append(n).append(" AND code = :c").append(n).append(')');
    }
    sql.append(" ORDER BY ").append(keyColumn);
    var spec = jdbc.sql(sql.toString());
    for (int n = 0; n < list.size(); n++) {
      spec = spec.param("t" + n, list.get(n).itemType().name()).param("c" + n, list.get(n).code());
    }
    out.addAll(spec.query(UUID.class).list());
    return out;
  }
}

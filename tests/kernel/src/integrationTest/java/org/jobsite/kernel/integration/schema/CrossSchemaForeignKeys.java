package org.jobsite.kernel.integration.schema;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * R24 detector (Foundations §4 R24, §6.4): every FOREIGN KEY whose referenced table lives in a
 * different schema than the constraint's table. Two independent sources: {@code pg_constraint}
 * (authoritative) and {@code information_schema.table_constraints} + {@code
 * constraint_column_usage} (the wording of R24).
 */
public final class CrossSchemaForeignKeys {
  private CrossSchemaForeignKeys() {}

  private static final String PG_CONSTRAINT =
      """
      SELECT ns.nspname || '.' || cl.relname || ' (' || con.conname || ') -> '
             || fns.nspname || '.' || fcl.relname
      FROM pg_constraint con
      JOIN pg_class cl      ON cl.oid = con.conrelid
      JOIN pg_namespace ns  ON ns.oid = cl.relnamespace
      JOIN pg_class fcl     ON fcl.oid = con.confrelid
      JOIN pg_namespace fns ON fns.oid = fcl.relnamespace
      WHERE con.contype = 'f' AND ns.nspname <> fns.nspname
      ORDER BY 1
      """;

  private static final String INFORMATION_SCHEMA =
      """
      SELECT DISTINCT tc.table_schema || '.' || tc.table_name || ' (' || tc.constraint_name
             || ') -> ' || ccu.table_schema || '.' || ccu.table_name
      FROM information_schema.table_constraints tc
      JOIN information_schema.constraint_column_usage ccu
        ON ccu.constraint_schema = tc.constraint_schema
       AND ccu.constraint_name = tc.constraint_name
      WHERE tc.constraint_type = 'FOREIGN KEY' AND ccu.table_schema <> tc.table_schema
      ORDER BY 1
      """;

  public static List<String> find(Connection connection) throws SQLException {
    List<String> found = new ArrayList<>(query(connection, PG_CONSTRAINT));
    for (String s : query(connection, INFORMATION_SCHEMA)) {
      if (!found.contains(s)) {
        found.add(s);
      }
    }
    return found;
  }

  private static List<String> query(Connection connection, String sql) throws SQLException {
    List<String> rows = new ArrayList<>();
    try (Statement st = connection.createStatement();
        ResultSet rs = st.executeQuery(sql)) {
      while (rs.next()) {
        rows.add(rs.getString(1));
      }
    }
    return rows;
  }
}

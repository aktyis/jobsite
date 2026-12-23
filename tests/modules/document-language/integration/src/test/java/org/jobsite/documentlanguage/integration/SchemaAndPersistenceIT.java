package org.jobsite.documentlanguage.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.integration.support.DocumentLanguageIntegrationTest;
import org.jobsite.documentlanguage.integration.support.RealFiles;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S1/S2 — Flyway V1 with db/kernel, §11 table, repository round trip (Foundations §10.5). */
class SchemaAndPersistenceIT extends DocumentLanguageIntegrationTest {

  @Test
  @DisplayName(
      "T-BC03-I01 Flyway V1 (with db/kernel) creates schema document_language with document, outbox, inbox; no failed migration")
  void schemaMigrated() {
    List<String> tables =
        jdbc.sql(
                "SELECT table_name FROM information_schema.tables"
                    + " WHERE table_schema = 'document_language'")
            .query(String.class)
            .list();
    assertThat(tables).contains("document", "outbox", "inbox");
    assertThat(
            count(
                "SELECT count(*) FROM document_language.flyway_schema_history WHERE success = false"))
        .isZero();
  }

  @Test
  @DisplayName(
      "T-BC03-I01 §11 table document has exactly the listed columns, SQL types and nullability")
  void documentColumns() {
    Map<String, String> expected =
        Map.ofEntries(
            Map.entry("document_id", "uuid NO"),
            Map.entry("owner_type", "character varying(16) NO"),
            Map.entry("owner_id", "uuid NO"),
            Map.entry("purpose", "character varying(32) NO"),
            Map.entry("original_filename", "character varying(255) YES"),
            Map.entry("content_type", "character varying(100) NO"),
            Map.entry("size_bytes", "bigint NO"),
            Map.entry("sha256", "character(64) NO"),
            Map.entry("storage_key", "character varying(512) NO"),
            Map.entry("uploaded_at", "timestamp with time zone NO"),
            Map.entry("deleted_at", "timestamp with time zone YES"));
    List<Map<String, Object>> rows =
        jdbc.sql(
                "SELECT a.attname AS name,"
                    + " format_type(a.atttypid, a.atttypmod) AS type,"
                    + " CASE WHEN a.attnotnull THEN 'NO' ELSE 'YES' END AS nullable"
                    + " FROM pg_attribute a"
                    + " WHERE a.attrelid = 'document_language.document'::regclass"
                    + " AND a.attnum > 0 AND NOT a.attisdropped")
            .query()
            .listOfRows();
    Map<String, String> actual =
        rows.stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    r -> (String) r.get("name"), r -> r.get("type") + " " + r.get("nullable")));
    assertThat(actual).isEqualTo(expected);
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.table_constraints"
                    + " WHERE table_schema = 'document_language' AND table_name = 'document'"
                    + " AND constraint_type = 'PRIMARY KEY'"))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC03-I01 §11 indexes: unique ux_document_storage_key; partial ix_document_owner and ix_document_owner_purpose where deleted_at is null")
  void indexes() {
    Map<String, String> defs =
        jdbc
            .sql(
                "SELECT indexname, indexdef FROM pg_indexes"
                    + " WHERE schemaname = 'document_language' AND tablename = 'document'")
            .query()
            .listOfRows()
            .stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    r -> (String) r.get("indexname"), r -> (String) r.get("indexdef")));

    assertThat(defs.get("ux_document_storage_key"))
        .isNotNull()
        .startsWith("CREATE UNIQUE INDEX")
        .contains("(storage_key)");
    assertThat(defs.get("ix_document_owner"))
        .isNotNull()
        .contains("(owner_type, owner_id)")
        .contains("WHERE (deleted_at IS NULL)");
    assertThat(defs.get("ix_document_owner_purpose"))
        .isNotNull()
        .contains("(owner_type, owner_id, purpose)")
        .contains("WHERE (deleted_at IS NULL)");
  }

  @Test
  @DisplayName("T-BC03-I01 Foundations §6.4 R23: schema document_language has no foreign keys")
  void noForeignKeys() {
    assertThat(
            count(
                "SELECT count(*) FROM information_schema.table_constraints"
                    + " WHERE table_schema = 'document_language' AND constraint_type = 'FOREIGN KEY'"))
        .isZero();
  }

  @Test
  @DisplayName(
      "AC-BC03-01 Foundations §10.5 round trip: a stored CV is a document row with detected type, size, sha256 and key without filename; find returns it; delete sets deleted_at")
  void roundTrip() {
    UUID seeker = newOwner();
    byte[] pdf = RealFiles.textPdf("Round trip CV");

    StoredDocumentView view =
        assertSuccess(
            store(OwnerType.JOB_SEEKER, seeker, DocumentPurpose.CV, "round-trip.pdf", pdf));
    DocumentId id = view.documentId();

    Map<String, Object> row =
        jdbc.sql("SELECT * FROM document_language.document WHERE document_id = :id")
            .param("id", id.value())
            .query()
            .singleRow();
    assertThat(row.get("owner_type")).isEqualTo("JOB_SEEKER");
    assertThat(row.get("owner_id")).isEqualTo(seeker);
    assertThat(row.get("purpose")).isEqualTo("CV");
    assertThat(row.get("original_filename")).isEqualTo("round-trip.pdf");
    assertThat(row.get("content_type")).isEqualTo("application/pdf");
    assertThat(((Number) row.get("size_bytes")).longValue()).isEqualTo(pdf.length);
    assertThat(row.get("sha256")).isEqualTo(RealFiles.sha256Hex(pdf));
    assertThat((String) row.get("storage_key"))
        .contains(seeker.toString())
        .contains(id.value().toString())
        .doesNotContain("round-trip");
    assertThat(row.get("deleted_at")).isNull();
    // timestamptz keeps microseconds; Clock.systemUTC() may have nanoseconds (Linux).
    assertThat(documentStore.find(id).map(SchemaAndPersistenceIT::micros)).contains(micros(view));

    assertSuccess(documentStore.delete(id));

    assertThat(
            count(
                "SELECT count(*) FROM document_language.document"
                    + " WHERE document_id = ? AND deleted_at IS NOT NULL",
                id.value()))
        .isOne();
    assertThat(documentStore.find(id)).isEmpty();
    assertFailure(
        documentStore.signedUrl(id, Duration.ofMinutes(5)), "DOCUMENT_LANGUAGE_NOT_FOUND");
  }

  private static StoredDocumentView micros(StoredDocumentView v) {
    return new StoredDocumentView(
        v.documentId(),
        v.ownerType(),
        v.ownerId(),
        v.purpose(),
        v.originalFilename(),
        v.contentType(),
        v.sizeBytes(),
        v.uploadedAt().truncatedTo(ChronoUnit.MICROS));
  }

  @Test
  @DisplayName(
      "AC-BC03-02 the real detector rejects PNG bytes named cv.pdf with UNSUPPORTED_FORMAT and writes no row")
  void realDetectorRejectsMasquerade() {
    UUID seeker = newOwner();

    assertFailure(
        store(OwnerType.JOB_SEEKER, seeker, DocumentPurpose.CV, "cv.pdf", RealFiles.pngLogo()),
        "DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT");

    assertThat(count("SELECT count(*) FROM document_language.document WHERE owner_id = ?", seeker))
        .isZero();
  }
}

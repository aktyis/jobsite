package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/**
 * Slice S1 — schema, baseline release 1, reference-list read (BC-02 §11; Flyway V1–V5 per
 * Q-BC02-P01; INV-08, INV-09 baseline exception; AC-06, 16, 18, 19).
 */
class BaselineSchemaIT extends TaxonomyIntegrationTest {

  private static final List<String> TABLES =
      List.of(
          "skill",
          "skill_synonym",
          "occupation",
          "training_program",
          "reference_list",
          "reference_list_item",
          "taxonomy_change_set",
          "proposed_change",
          "taxonomy_release",
          "taxonomy_release_change",
          "outbox",
          "inbox");

  /** §11 baseline governorates in table order: code, label_en, label_ar, region. */
  private static final List<List<String>> GOVERNORATES =
      List.of(
          List.of("PS-JEN", "Jenin", "جنين", "WEST_BANK"),
          List.of("PS-TBS", "Tubas", "طوباس", "WEST_BANK"),
          List.of("PS-TKM", "Tulkarm", "طولكرم", "WEST_BANK"),
          List.of("PS-NBS", "Nablus", "نابلس", "WEST_BANK"),
          List.of("PS-QQA", "Qalqilya", "قلقيلية", "WEST_BANK"),
          List.of("PS-SLT", "Salfit", "سلفيت", "WEST_BANK"),
          List.of("PS-RBH", "Ramallah and Al-Bireh", "رام الله والبيرة", "WEST_BANK"),
          List.of("PS-JRH", "Jericho and Al-Aghwar", "أريحا والأغوار", "WEST_BANK"),
          List.of("PS-JEM", "Jerusalem", "القدس", "WEST_BANK"),
          List.of("PS-BTH", "Bethlehem", "بيت لحم", "WEST_BANK"),
          List.of("PS-HBN", "Hebron", "الخليل", "WEST_BANK"),
          List.of("PS-NGZ", "North Gaza", "شمال غزة", "GAZA"),
          List.of("PS-GZA", "Gaza", "غزة", "GAZA"),
          List.of("PS-DEB", "Deir al-Balah", "دير البلح", "GAZA"),
          List.of("PS-KYS", "Khan Yunis", "خان يونس", "GAZA"),
          List.of("PS-RFH", "Rafah", "رفح", "GAZA"));

  /** §11 baseline language levels: code, label_en, label_ar (order = position + 1). */
  private static final List<List<String>> LANGUAGE_LEVELS =
      List.of(
          List.of("BASIC", "Basic", "أساسي"),
          List.of("INTERMEDIATE", "Intermediate", "متوسط"),
          List.of("ADVANCED", "Advanced", "متقدم"),
          List.of("FLUENT", "Fluent", "طليق"),
          List.of("NATIVE", "Native", "لغة أم"));

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  @Test
  @DisplayName(
      "T-BC02-I01 Flyway (db/kernel + module migrations) builds schema taxonomy with every §11 table, outbox and inbox, pg_trgm, no failed migration")
  void schemaMigrated() {
    List<String> tables =
        jdbc.sql("SELECT table_name FROM information_schema.tables WHERE table_schema = 'taxonomy'")
            .query(String.class)
            .list();
    assertThat(tables).containsAll(TABLES);
    assertThat(count("SELECT count(*) FROM pg_extension WHERE extname = 'pg_trgm'")).isOne();
    assertThat(count("SELECT count(*) FROM taxonomy.flyway_schema_history WHERE success = false"))
        .isZero();
    assertThat(
            count("SELECT count(*) FROM taxonomy.flyway_schema_history WHERE version IS NOT NULL"))
        .as("db/kernel V0_1 + module migrations V1 .. V5 (Q-BC02-P01)")
        .isGreaterThanOrEqualTo(6);
  }

  @Test
  @DisplayName("T-BC02-I01 R23 no foreign key of schema taxonomy references another schema")
  void noCrossSchemaForeignKeys() {
    long crossSchema =
        count(
            "SELECT count(*) FROM pg_constraint c"
                + " JOIN pg_class src ON src.oid = c.conrelid"
                + " JOIN pg_namespace sn ON sn.oid = src.relnamespace"
                + " JOIN pg_class dst ON dst.oid = c.confrelid"
                + " JOIN pg_namespace dn ON dn.oid = dst.relnamespace"
                + " WHERE c.contype = 'f' AND (sn.nspname = 'taxonomy') <> (dn.nspname = 'taxonomy')");
    assertThat(crossSchema).isZero();
  }

  @Test
  @DisplayName(
      "T-BC02-I01 the six reference lists exist; EDUCATION_LEVEL, COMPANY_SIZE and LANGUAGE_LEVEL are ordered")
  void sixReferenceLists() {
    List<Map<String, Object>> lists =
        jdbc.sql("SELECT list_key, ordered FROM taxonomy.reference_list ORDER BY list_key")
            .query()
            .listOfRows();

    assertThat(lists)
        .extracting(r -> r.get("list_key") + "=" + r.get("ordered"))
        .containsExactlyInAnyOrder(
            "EDUCATION_LEVEL=true",
            "INDUSTRY=false",
            "COMPANY_SIZE=true",
            "GOVERNORATE=false",
            "LOCALITY=false",
            "LANGUAGE_LEVEL=true");
    for (ReferenceListKey key : ReferenceListKey.values()) {
      assertThat(reader.referenceList(key, false)).as("referenceList(%s)", key).isPresent();
    }
  }

  @Test
  @DisplayName(
      "T-BC02-I04 AC-BC02-06 UPDATE or DELETE on taxonomy_release / taxonomy_release_change is rejected by the trigger")
  void releasesImmutable() {
    assertThatThrownBy(() ->
            jdbc.sql("UPDATE taxonomy.taxonomy_release SET published_at = now() WHERE version = 1")
                .update())
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(
            () -> jdbc.sql("DELETE FROM taxonomy.taxonomy_release WHERE version = 1").update())
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() ->
            jdbc.sql(
                    "UPDATE taxonomy.taxonomy_release_change SET change_type = 'RETIRED'"
                        + " WHERE version = 1")
                .update())
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() ->
            jdbc.sql("DELETE FROM taxonomy.taxonomy_release_change WHERE version = 1").update())
        .isInstanceOf(DataAccessException.class);
    assertThat(count("SELECT count(*) FROM taxonomy.taxonomy_release_change WHERE version = 1"))
        .isEqualTo(21);
  }

  @Test
  @DisplayName(
      "T-BC02-I09 AC-BC02-18 AC-BC02-16 a fresh installation is at version 1 with 16 ACTIVE governorates (11 WEST_BANK + 5 GAZA) and 5 language levels, and no #36 for release 1")
  void baselineRelease() {
    assertThat(reader.currentVersion()).isEqualTo(new TaxonomyVersion(1));

    ReferenceListView governorates =
        reader.referenceList(ReferenceListKey.GOVERNORATE, false).orElseThrow();
    assertThat(governorates.items()).hasSize(16);
    assertThat(governorates.items())
        .allSatisfy(g -> {
          assertThat(g.status()).isEqualTo(TaxonomyItemStatus.ACTIVE);
          assertThat(g.labelAr()).isNotBlank();
          assertThat(g.labelEn()).isNotBlank();
        });
    assertThat(governorates.items())
        .filteredOn(g -> "WEST_BANK".equals(g.attributes().get("region")))
        .hasSize(11);
    assertThat(governorates.items())
        .filteredOn(g -> "GAZA".equals(g.attributes().get("region")))
        .hasSize(5);
    assertThat(
            governorates.items().stream()
                .sorted(java.util.Comparator.comparingInt(ReferenceItemView::order))
                .map(g -> List.of(g.code(), g.labelEn(), g.labelAr(), g.attributes().get("region")))
                .toList())
        .as("codes, labels and regions in §11 table order")
        .isEqualTo(GOVERNORATES);
    assertThat(reader.referenceList(ReferenceListKey.LANGUAGE_LEVEL, false).orElseThrow().items())
        .hasSize(5)
        .allSatisfy(l -> assertThat(l.status()).isEqualTo(TaxonomyItemStatus.ACTIVE));
    assertThat(
            count(
                "SELECT count(*) FROM taxonomy.outbox WHERE event_type = 'TaxonomyUpdated'"
                    + " AND (payload ->> 'taxonomyVersion') = '1'"))
        .as("baseline release 1 emits no #36 (INV-BC02-09 exception)")
        .isZero();
  }

  @Test
  @DisplayName(
      "T-BC02-I09 AC-BC02-18 baseline release 1 is published by the nil UUID without change set and lists 21 REFERENCE_ITEM ADDED changes")
  void baselineReleaseRecord() {
    Map<String, Object> row =
        jdbc.sql(
                "SELECT published_by, change_set_id, published_at FROM taxonomy.taxonomy_release"
                    + " WHERE version = 1")
            .query()
            .singleRow();
    assertThat(row.get("published_by")).isEqualTo(new UUID(0, 0));
    assertThat(row.get("change_set_id")).isNull();
    assertThat(row.get("published_at")).isNotNull();

    TaxonomyReleaseView release = reader.release(new TaxonomyVersion(1)).orElseThrow();
    assertThat(release.changes()).hasSize(21);
    assertThat(release.changes())
        .allSatisfy(c -> {
          assertThat(c.itemType()).isEqualTo(TaxonomyItemType.REFERENCE_ITEM);
          assertThat(c.changeType()).isEqualTo(ChangeType.ADDED);
        });
    assertThat(release.changes())
        .contains(
            new TaxonomyChange(
                TaxonomyItemType.REFERENCE_ITEM, "GOVERNORATE:PS-NBS", ChangeType.ADDED),
            new TaxonomyChange(
                TaxonomyItemType.REFERENCE_ITEM, "LANGUAGE_LEVEL:FLUENT", ChangeType.ADDED));
    assertThat(reader.releasesSince(new TaxonomyVersion(1))).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC02-I12 AC-BC02-19 LANGUAGE_LEVEL is ordered: BASIC, INTERMEDIATE, ADVANCED, FLUENT, NATIVE with order 1..5, introduced in version 1; FLUENT ACTIVE, C1 absent")
  void languageLevels() {
    ReferenceListView levels =
        reader.referenceList(ReferenceListKey.LANGUAGE_LEVEL, false).orElseThrow();

    assertThat(levels.ordered()).isTrue();
    assertThat(
            levels.items().stream()
                .sorted(java.util.Comparator.comparingInt(ReferenceItemView::order))
                .map(l -> List.of(l.code(), l.labelEn(), l.labelAr()))
                .toList())
        .isEqualTo(LANGUAGE_LEVELS);
    assertThat(levels.items())
        .extracting(ReferenceItemView::code, ReferenceItemView::order)
        .containsExactlyInAnyOrder(
            tuple("BASIC", 1),
            tuple("INTERMEDIATE", 2),
            tuple("ADVANCED", 3),
            tuple("FLUENT", 4),
            tuple("NATIVE", 5));
    assertThat(levels.items())
        .filteredOn(l -> l.code().equals("FLUENT"))
        .singleElement()
        .satisfies(l -> assertThat(l.status()).isEqualTo(TaxonomyItemStatus.ACTIVE));
    assertThat(levels.items()).extracting(ReferenceItemView::code).doesNotContain("C1");
    assertThat(levels.items()).allSatisfy(l -> assertThat(l.attributes()).isEmpty());
    assertThat(
            jdbc.sql(
                    "SELECT DISTINCT introduced_in_version FROM taxonomy.reference_list_item"
                        + " WHERE list_key = 'LANGUAGE_LEVEL'")
                .query(Long.class)
                .list())
        .containsExactly(1L);
  }
}

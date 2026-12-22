package org.jobsite.partnerintegration.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.partnerintegration.domain.Fixtures.NOW;
import static org.jobsite.partnerintegration.domain.Fixtures.row;
import static org.jobsite.partnerintegration.domain.Fixtures.validRow;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalLocation;
import org.jobsite.partnerintegration.domain.event.PartnerEvent;
import org.jobsite.partnerintegration.domain.model.Attempt;
import org.jobsite.partnerintegration.domain.model.ComplianceIssue;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.FieldTransform;
import org.jobsite.partnerintegration.domain.model.MappingState;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.model.StandardField;
import org.jobsite.partnerintegration.domain.model.TaggedJob;
import org.jobsite.partnerintegration.domain.service.PartnerJobImporter;
import org.jobsite.partnerintegration.domain.service.PartnerJobTranslator;
import org.jobsite.partnerintegration.domain.service.PayloadHasher;
import org.jobsite.partnerintegration.domain.service.SourceTagger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImportServicesTest {

  private final PartnerJobTranslator translator = new PartnerJobTranslator();
  private final SourceTagger tagger = new SourceTagger();
  private final Fixtures.FakePort port = new Fixtures.FakePort();
  private final PartnerJobImporter importer = new PartnerJobImporter(translator, tagger, port);

  private static DataMappingVersion mapping(Set<FieldMapping> m) {
    return DataMappingVersion.restore(1, m, MappingState.ACTIVE, NOW, NOW, null);
  }

  /** prepare, then record, as the import handler does after its hash check. */
  private Attempt<TaggedJob> importJob(PartnerJobSite p, RawPartnerJob raw) {
    Attempt<TaggedJob> a = importer.prepare(p, raw);
    if (a.isOk()) {
      assertThat(p.recordImported(a.value(), NOW).isSuccess()).isTrue();
    }
    return a;
  }

  private DataMappingVersion standard() {
    return mapping(Fixtures.completeMappings());
  }

  private static Set<FieldMapping> plus(FieldMapping extra) {
    Set<FieldMapping> s = new HashSet<>(Fixtures.completeMappings());
    s.add(extra);
    return s;
  }

  @Test
  @DisplayName(
      "T-BC08-U13 DateFormat: 31/12/2026 parses; 2026-31-12 fails naming VALID_THROUGH only")
  void u13DateFormat() {
    Attempt<CanonicalJobPosting> ok = translator.translate(validRow(), standard());
    assertThat(ok.value().validThrough()).isEqualTo(LocalDate.of(2026, 12, 31));
    assertThat(ok.value().datePosted()).isEqualTo(LocalDate.of(2026, 12, 1));

    RawPartnerJob bad =
        row(
            1,
            "job_id",
            "R-1",
            "title",
            "T",
            "details",
            "D",
            "posted",
            "01/12/2026",
            "deadline",
            "2026-31-12",
            "type",
            "Full time",
            "city",
            "Hebron",
            "link",
            "https://x.ps/1");
    Attempt<CanonicalJobPosting> failed = translator.translate(bad, standard());

    assertThat(failed.isOk()).isFalse();
    assertThat(failed.rejection().code()).isEqualTo(PartnerIntegrationErrors.TRANSFORM_FAILED);
    assertThat(failed.rejection().field()).isEqualTo("VALID_THROUGH");
    assertThat(failed.rejection().message()).doesNotContain("2026-31-12");
  }

  @Test
  @DisplayName("T-BC08-U14 EnumLookup: Arabic and English keys, unknown value fails")
  void u14EnumLookup() {
    assertThat(translator.translate(validRow(), standard()).value().employmentType())
        .containsExactly("FULL_TIME");
    RawPartnerJob arabic =
        row(
            1,
            "job_id",
            "R-1",
            "title",
            "T",
            "details",
            "D",
            "posted",
            "01/12/2026",
            "deadline",
            "31/12/2026",
            "type",
            " تدريب ",
            "city",
            "Hebron",
            "link",
            "https://x.ps/1");
    assertThat(translator.translate(arabic, standard()).value().employmentType())
        .containsExactly("INTERN");
    RawPartnerJob unknown =
        row(
            1,
            "job_id",
            "R-1",
            "title",
            "T",
            "details",
            "D",
            "posted",
            "01/12/2026",
            "deadline",
            "31/12/2026",
            "type",
            "Weekend",
            "city",
            "Hebron",
            "link",
            "https://x.ps/1");
    Attempt<CanonicalJobPosting> failed = translator.translate(unknown, standard());
    assertThat(failed.rejection().field()).isEqualTo("EMPLOYMENT_TYPE");
    assertThat(failed.rejection().message()).doesNotContain("Weekend");
  }

  @Test
  @DisplayName("T-BC08-U15 unmapped partner columns leave no trace; a missing mapped column fails")
  void u15UnmappedIgnored() {
    CanonicalJobPosting job = translator.translate(validRow(), standard()).value();

    assertThat(job.toString()).doesNotContain("SECRET").doesNotContain("partner_notes");
    RawPartnerJob noDeadline =
        row(
            1,
            "job_id",
            "R-1",
            "title",
            "T",
            "details",
            "D",
            "posted",
            "01/12/2026",
            "type",
            "Full time",
            "city",
            "Hebron",
            "link",
            "https://x.ps/1");
    Attempt<CanonicalJobPosting> missing = translator.translate(noDeadline, standard());
    assertThat(missing.rejection().code()).isEqualTo(PartnerIntegrationErrors.TRANSFORM_FAILED);
    assertThat(missing.rejection().field()).isEqualTo("VALID_THROUGH");
  }

  @Test
  @DisplayName("translator: every standard field converts to its canonical type")
  void typedConversions() {
    Set<FieldMapping> all =
        Set.of(
            new FieldMapping("c_lang", StandardField.IN_LANGUAGE, null),
            new FieldMapping("c_posted", StandardField.DATE_POSTED, null),
            new FieldMapping(
                "c_type", StandardField.EMPLOYMENT_TYPE, new FieldTransform.SplitList("|")),
            new FieldMapping("c_gov", StandardField.JOB_LOCATION_GOVERNORATE, null),
            new FieldMapping("c_loc", StandardField.JOB_LOCATION_LOCALITY, null),
            new FieldMapping("c_locType", StandardField.JOB_LOCATION_TYPE, null),
            new FieldMapping("c_occ", StandardField.OCCUPATIONAL_CATEGORY, null),
            new FieldMapping("c_skills", StandardField.SKILLS, new FieldTransform.SplitList(";")),
            new FieldMapping("c_edu", StandardField.EDUCATION_REQUIREMENTS, null),
            new FieldMapping("c_min", StandardField.EXPERIENCE_MIN_YEARS, null),
            new FieldMapping("c_max", StandardField.EXPERIENCE_MAX_YEARS, null),
            new FieldMapping("c_smin", StandardField.BASE_SALARY_MIN, null),
            new FieldMapping("c_smax", StandardField.BASE_SALARY_MAX, null),
            new FieldMapping("c_cur", StandardField.SALARY_CURRENCY, null),
            new FieldMapping("c_open", StandardField.TOTAL_JOB_OPENINGS, null),
            new FieldMapping("c_url", StandardField.URL, null),
            new FieldMapping("c_hire", StandardField.HIRING_ORGANIZATION_NAME, null),
            new FieldMapping("c_empty", StandardField.TITLE, null));
    RawPartnerJob r =
        row(
            1,
            "c_lang",
            "AR",
            "c_posted",
            "2026-12-01",
            "c_type",
            "FULL_TIME| PART_TIME |",
            "c_gov",
            "Hebron",
            "c_loc",
            "Dura",
            "c_locType",
            "TELECOMMUTE",
            "c_occ",
            "2411",
            "c_skills",
            "Excel; Word;;",
            "c_edu",
            "BACHELOR",
            "c_min",
            "2",
            "c_max",
            "5",
            "c_smin",
            "1000.50",
            "c_smax",
            "2000",
            "c_cur",
            "ILS",
            "c_open",
            "3",
            "c_url",
            "https://x.ps/1",
            "c_hire",
            "Acme",
            "c_empty",
            "  ");

    CanonicalJobPosting j = translator.translate(r, mapping(all)).value();

    assertThat(j.inLanguage()).isEqualTo(Language.AR);
    assertThat(j.datePosted()).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(j.employmentType()).containsExactly("FULL_TIME", "PART_TIME");
    assertThat(j.jobLocation()).isEqualTo(new CanonicalLocation("Hebron", "Dura"));
    assertThat(j.jobLocationType()).isEqualTo("TELECOMMUTE");
    assertThat(j.occupationalCategory()).isEqualTo("2411");
    assertThat(j.skills()).containsExactly("Excel", "Word");
    assertThat(j.educationRequirements()).isEqualTo("BACHELOR");
    assertThat(j.experienceMinYears()).isEqualTo(2);
    assertThat(j.experienceMaxYears()).isEqualTo(5);
    assertThat(j.baseSalaryMin()).isEqualByComparingTo(new BigDecimal("1000.50"));
    assertThat(j.baseSalaryMax()).isEqualByComparingTo(new BigDecimal("2000"));
    assertThat(j.salaryCurrency()).isEqualTo("ILS");
    assertThat(j.totalJobOpenings()).isEqualTo(3);
    assertThat(j.url()).isEqualTo(URI.create("https://x.ps/1"));
    assertThat(j.hiringOrganizationName()).isEqualTo("Acme");
    assertThat(j.title()).isNull();
  }

  @Test
  @DisplayName("translator: invalid typed values fail naming the field, never the value")
  void typedFailures() {
    for (Object[] c :
        new Object[][] {
          {StandardField.IN_LANGUAGE, "fr"},
          {StandardField.DATE_POSTED, "yesterday"},
          {StandardField.EXPERIENCE_MIN_YEARS, "two"},
          {StandardField.BASE_SALARY_MIN, "lots"},
          {StandardField.URL, "ht tp://bad url"},
          {StandardField.EMPLOYMENT_TYPE, "SOMETIMES"},
        }) {
      StandardField f = (StandardField) c[0];
      Attempt<CanonicalJobPosting> a =
          translator.translate(
              row(1, "col", (String) c[1]), mapping(Set.of(new FieldMapping("col", f, null))));
      assertThat(a.isOk()).as("%s", f).isFalse();
      assertThat(a.rejection().field()).isEqualTo(f.name());
      assertThat(a.rejection().message()).doesNotContain((String) c[1]);
    }
    Attempt<CanonicalJobPosting> split =
        translator.translate(
            row(1, "col", "FULL_TIME;SOMETIMES"),
            mapping(
                Set.of(
                    new FieldMapping(
                        "col", StandardField.EMPLOYMENT_TYPE, new FieldTransform.SplitList(";")))));
    assertThat(split.rejection().field()).isEqualTo("EMPLOYMENT_TYPE");
    Attempt<CanonicalJobPosting> fmt =
        translator.translate(
            row(1, "col", "x"),
            mapping(
                Set.of(
                    new FieldMapping(
                        "col",
                        StandardField.VALID_THROUGH,
                        new FieldTransform.DateFormat("dd/MM/yyyy")))));
    assertThat(fmt.rejection().field()).isEqualTo("VALID_THROUGH");
    Attempt<CanonicalJobPosting> onlySeps =
        translator.translate(
            row(1, "col", " ; ; "),
            mapping(
                Set.of(
                    new FieldMapping(
                        "col", StandardField.SKILLS, new FieldTransform.SplitList(";")))));
    assertThat(onlySeps.value().skills()).isEmpty();
  }

  @Test
  @DisplayName("T-BC08-U16 SourceTagger: sourceName without www., backlink, hiring-org fallback")
  void u16Tagger() {
    PartnerJobSite p = Fixtures.importReady();
    CanonicalJobPosting job = translator.translate(validRow(), standard()).value();

    TaggedJob tagged = tagger.tag(p, job).value();

    assertThat(tagged.attribution().sourceName()).isEqualTo("samplejobsite.ps");
    assertThat(tagged.attribution().backlinkUrl())
        .isEqualTo(URI.create("https://samplejobsite.ps/j/42"));
    assertThat(tagged.job().hiringOrganizationName()).isEqualTo("samplejobsite.ps");
    assertThat(tagged.ref().value()).isEqualTo("R-1");
    assertThat(tagged.job().title()).isEqualTo("Accountant");

    RawPartnerJob withCompany =
        row(
            1,
            "job_id",
            "R-1",
            "title",
            "T",
            "details",
            "D",
            "posted",
            "01/12/2026",
            "deadline",
            "31/12/2026",
            "type",
            "Full time",
            "city",
            "Hebron",
            "link",
            "https://x.ps/1",
            "company",
            "Acme");
    CanonicalJobPosting company =
        translator
            .translate(
                withCompany,
                mapping(
                    plus(
                        new FieldMapping("company", StandardField.HIRING_ORGANIZATION_NAME, null))))
            .value();
    assertThat(tagger.tag(p, company).value().job().hiringOrganizationName()).isEqualTo("Acme");

    CanonicalJobPosting noUrl =
        new CanonicalJobPosting(
            null, null, null, null, null, List.of(), null, null, null, null, List.of(), null, null,
            null, null, null, null, null, null, "R-1");
    Attempt<TaggedJob> missing = tagger.tag(p, noUrl);
    assertThat(missing.rejection().code()).isEqualTo(PartnerIntegrationErrors.BACKLINK_MISSING);
  }

  @Test
  @DisplayName("T-BC08-U19 row without identifier: IDENTIFIER_MISSING; too long: TRANSFORM_FAILED")
  void u19IdentifierMissing() {
    PartnerJobSite p = Fixtures.importReady();
    CanonicalJobPosting noId =
        translator
            .translate(
                row(
                    1,
                    "job_id",
                    "",
                    "title",
                    "T",
                    "details",
                    "D",
                    "posted",
                    "01/12/2026",
                    "deadline",
                    "31/12/2026",
                    "type",
                    "Full time",
                    "city",
                    "Hebron",
                    "link",
                    "https://x.ps/1"),
                standard())
            .value();

    assertThat(tagger.tag(p, noId).rejection().code())
        .isEqualTo(PartnerIntegrationErrors.IDENTIFIER_MISSING);
    assertThat(tagger.tag(p, noId).rejection().field()).isEqualTo("IDENTIFIER");
    Attempt<CanonicalJobPosting> longId =
        translator.translate(
            row(
                1,
                "job_id",
                "x".repeat(256),
                "title",
                "T",
                "details",
                "D",
                "posted",
                "01/12/2026",
                "deadline",
                "31/12/2026",
                "type",
                "Full time",
                "city",
                "Hebron",
                "link",
                "https://x.ps/1"),
            standard());
    assertThat(tagger.tag(p, longId.value()).rejection().code())
        .isEqualTo(PartnerIntegrationErrors.TRANSFORM_FAILED);
  }

  @Test
  @DisplayName("T-BC08-U18 compliant row: JobImported recorded with the kernel canonical job")
  void u18Imported() {
    PartnerJobSite p = Fixtures.importReady();

    Attempt<TaggedJob> a = importJob(p, validRow());

    assertThat(a.isOk()).isTrue();
    assertThat(p.pullEvents())
        .containsExactly(
            new PartnerEvent.JobImported(
                Fixtures.ID,
                "R-1",
                a.value().job(),
                URI.create("https://samplejobsite.ps/j/42"),
                "samplejobsite.ps",
                NOW));
    assertThat(p.status())
        .isEqualTo(org.jobsite.partnerintegration.domain.model.PartnerStatus.APPROVED);
    assertThat(port.calls).isOne();
  }

  @Test
  @DisplayName(
      "T-BC08-U17 non-compliant row: SCHEMA_ORG_NONCOMPLIANT with field and rules; no event")
  void u17NonCompliant() {
    PartnerJobSite p = Fixtures.importReady();
    port.issues = List.of(new ComplianceIssue("validThrough", "NOT_IN_PAST", "raw message"));

    Attempt<TaggedJob> one = importJob(p, validRow());

    assertThat(one.rejection().code()).isEqualTo(PartnerIntegrationErrors.SCHEMA_ORG_NONCOMPLIANT);
    assertThat(one.rejection().field()).isEqualTo("validThrough");
    assertThat(one.rejection().message()).isEqualTo("validThrough:NOT_IN_PAST");
    assertThat(p.domainEvents()).isEmpty();

    port.issues =
        List.of(new ComplianceIssue("a", "R1", "m"), new ComplianceIssue(null, "R2", "m"));
    Attempt<TaggedJob> two = importJob(p, validRow());
    assertThat(two.rejection().field()).isNull();
    assertThat(two.rejection().message()).isEqualTo("a:R1; R2");
    assertThat(p.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("recordImported re-checks INV-BC08-05: a suspended partner raises no event")
  void recordGuard() {
    PartnerJobSite p = Fixtures.importReady();
    TaggedJob tagged = importer.prepare(p, validRow()).value();
    p.suspend(Fixtures.ADMIN, "abuse", NOW);

    assertThat(p.recordImported(tagged, NOW).error().code())
        .isEqualTo(PartnerIntegrationErrors.PARTNER_NOT_APPROVED);
    assertThat(p.domainEvents()).isEmpty();
    assertThat(importer.prepare(p, validRow()).isOk()).isFalse();
  }

  @Test
  @DisplayName("backlink must be an absolute http or https URL")
  void backlinkScheme() {
    for (String link : List.of("/j/1", "javascript:alert(1)", "ftp://x.ps/1")) {
      Attempt<CanonicalJobPosting> a =
          translator.translate(
              row(
                  1,
                  "job_id",
                  "R-1",
                  "title",
                  "T",
                  "details",
                  "D",
                  "posted",
                  "01/12/2026",
                  "deadline",
                  "31/12/2026",
                  "type",
                  "Full time",
                  "city",
                  "Hebron",
                  "link",
                  link),
              standard());
      assertThat(a.rejection().field()).as(link).isEqualTo("URL");
    }
  }

  @Test
  @DisplayName(
      "T-BC08-U12 importJob on a suspended partner: PARTNER_NOT_APPROVED, nothing is checked")
  void importGate() {
    PartnerJobSite p = Fixtures.registered();

    Attempt<TaggedJob> a = importJob(p, validRow());

    assertThat(a.rejection().code()).isEqualTo(PartnerIntegrationErrors.PARTNER_NOT_APPROVED);
    assertThat(a.rejection().field()).isNull();
    assertThat(port.calls).isZero();
    assertThat(p.domainEvents()).isEmpty();
    PartnerJobSite noMapping = Fixtures.approved();
    assertThat(importJob(noMapping, validRow()).rejection().code())
        .isEqualTo(PartnerIntegrationErrors.NO_ACTIVE_MAPPING);
  }

  @Test
  @DisplayName("importJob: a translation failure stops before the compliance port")
  void translationFailureSkipsPort() {
    PartnerJobSite p = Fixtures.importReady();
    RawPartnerJob bad = row(1, "job_id", "R-1");

    assertThat(importJob(p, bad).rejection().code())
        .isEqualTo(PartnerIntegrationErrors.TRANSFORM_FAILED);
    assertThat(port.calls).isZero();
    CanonicalJobPosting noUrl = translator.translate(validRow(), standard()).value();
    assertThat(noUrl).isNotNull();
    RawPartnerJob noLink =
        row(
            1,
            "job_id",
            "R-1",
            "title",
            "T",
            "details",
            "D",
            "posted",
            "01/12/2026",
            "deadline",
            "31/12/2026",
            "type",
            "Full time",
            "city",
            "Hebron",
            "link",
            "");
    assertThat(importJob(p, noLink).rejection().code())
        .isEqualTo(PartnerIntegrationErrors.BACKLINK_MISSING);
    assertThat(port.calls).isZero();
  }

  @Test
  @DisplayName("PayloadHasher: 64 lower-case hex, stable, sensitive to content and source")
  void hasher() {
    PartnerJobSite p = Fixtures.importReady();
    PayloadHasher hasher = new PayloadHasher();
    TaggedJob a = importJob(p, validRow()).value();
    TaggedJob same = importJob(p, validRow()).value();
    RawPartnerJob changed =
        row(
            1,
            "job_id",
            "R-1",
            "title",
            "Senior Accountant",
            "details",
            "Details",
            "posted",
            "01/12/2026",
            "deadline",
            "31/12/2026",
            "type",
            "Full time",
            "city",
            "Hebron",
            "link",
            "https://samplejobsite.ps/j/42");
    TaggedJob b = importJob(p, changed).value();

    assertThat(hasher.hash(a))
        .matches("[0-9a-f]{64}")
        .isEqualTo(hasher.hash(same))
        .isNotEqualTo(hasher.hash(b));
    TaggedJob otherSource =
        new TaggedJob(
            a.job(),
            new org.jobsite.partnerintegration.domain.model.SourceAttribution(
                "other.ps", a.attribution().backlinkUrl()),
            a.ref());
    assertThat(hasher.hash(otherSource)).isNotEqualTo(hasher.hash(a));
    TaggedJob otherLink =
        new TaggedJob(
            a.job(),
            new org.jobsite.partnerintegration.domain.model.SourceAttribution(
                "samplejobsite.ps", URI.create("https://samplejobsite.ps/j/43")),
            a.ref());
    assertThat(hasher.hash(otherLink)).isNotEqualTo(hasher.hash(a));
    // length prefixes keep field boundaries apart
    CanonicalJobPosting j1 = withTitleDescription("ab", "c");
    CanonicalJobPosting j2 = withTitleDescription("a", "bc");
    assertThat(hasher.hash(new TaggedJob(j1, a.attribution(), a.ref())))
        .isNotEqualTo(hasher.hash(new TaggedJob(j2, a.attribution(), a.ref())));
    assertThat(hasher.hash(a))
        .isEqualTo(hasher.hash(new TaggedJob(a.job(), a.attribution(), a.ref())));
    CanonicalJobPosting full =
        new CanonicalJobPosting(
            "t",
            "d",
            Language.EN,
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 2, 1),
            List.of("FULL_TIME"),
            "h",
            new CanonicalLocation("g", "l"),
            "TELECOMMUTE",
            "occ",
            List.of("s"),
            "edu",
            1,
            2,
            new BigDecimal("1.50"),
            new BigDecimal("2"),
            "ILS",
            3,
            URI.create("https://x.ps"),
            "id");
    assertThat(hasher.hash(new TaggedJob(full, a.attribution(), a.ref()))).matches("[0-9a-f]{64}");
    assertThat(Map.of()).isEmpty();
  }

  private static CanonicalJobPosting withTitleDescription(String title, String description) {
    return new CanonicalJobPosting(
        title,
        description,
        null,
        null,
        null,
        List.of(),
        null,
        null,
        null,
        null,
        List.of(),
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        URI.create("https://x.ps"),
        "R-1");
  }
}

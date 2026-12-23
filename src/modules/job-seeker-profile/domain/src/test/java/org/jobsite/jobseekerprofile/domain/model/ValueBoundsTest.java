package org.jobsite.jobseekerprofile.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.domain.model.Seekers.T0;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.junit.jupiter.api.Test;

/** T10: the field limits of package §11 and the U30 salary rules, at their boundaries. */
class ValueBoundsTest {

  private static final Currency ILS = Currency.getInstance("ILS");

  private static String email(int length) {
    String domain = "@example.ps";
    return "a".repeat(length - domain.length()) + domain;
  }

  @Test
  void emailUpTo254Characters() {
    assertThat(EmailAddress.of(null).error().code())
        .isEqualTo(JobSeekerProfileErrors.INVALID_EMAIL);
    assertThat(EmailAddress.of(email(254)).isSuccess()).isTrue();
    assertThat(EmailAddress.of(email(255)).isFailure()).isTrue();
    assertThat(EmailAddress.of("  Lina@Example.PS ").value().value()).isEqualTo("lina@example.ps");
  }

  @Test
  void namesUpTo100Characters() {
    assertThat(PersonName.of("a".repeat(100), "b").isSuccess()).isTrue();
    assertThat(PersonName.of("a".repeat(101), "b").error().code())
        .isEqualTo(JobSeekerProfileErrors.INVALID_NAME);
    assertThat(PersonName.of("a", "b".repeat(101)).isFailure()).isTrue();
    assertThat(PersonName.of(" ", "b").isFailure()).isTrue();
    assertThat(PersonName.of(" Lina ", "Haddad").value().firstName()).isEqualTo("Lina");
  }

  @Test
  void socialLinkLabelUpTo50AndUrlUpTo2048() {
    String base = "https://example.ps/";
    String url2048 = base + "a".repeat(2048 - base.length());
    assertThat(SocialLink.of("a".repeat(50), base).isSuccess()).isTrue();
    assertThat(SocialLink.of("a".repeat(51), base).error().code())
        .isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
    assertThat(SocialLink.of(" ", base).isFailure()).isTrue();
    assertThat(SocialLink.of("Blog", url2048).isSuccess()).isTrue();
    assertThat(SocialLink.of("Blog", url2048 + "a").error().code())
        .isEqualTo(JobSeekerProfileErrors.INVALID_URL);
    assertThat(SocialLink.of("Blog", null).error().code())
        .isEqualTo(JobSeekerProfileErrors.INVALID_URL);
    assertThat(SocialLink.of("Blog", "ftp://example.ps").isFailure()).isTrue();
  }

  @Test
  void userTextUpTo2000Characters() {
    assertThat(UserText.ofNullable("a".repeat(2000), Language.EN).value().text()).hasSize(2000);
    assertThat(UserText.ofNullable("a".repeat(2001), Language.EN).error().code())
        .isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
    assertThat(UserText.ofNullable(" ", Language.EN).value()).isNull();
  }

  @Test
  void deactivationReasonUpTo500Characters() {
    JobSeeker s = Seekers.active();
    assertThat(s.deactivate("a".repeat(501), false, true, T0).error().code())
        .isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
    assertThat(s.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(s.deactivate("a".repeat(500), false, true, T0).isSuccess()).isTrue();
  }

  @Test
  void documentRenameUpTo200Characters() {
    JobSeeker s = Seekers.active();
    DocumentId doc = new DocumentId(UUID.randomUUID());
    s.addSupplementaryDocument(new SupplementaryDocument(doc, "Certificate", T0));
    assertThat(s.renameSupplementaryDocument(doc, "a".repeat(201)).error().code())
        .isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
    assertThat(s.renameSupplementaryDocument(doc, "a".repeat(200)).isSuccess()).isTrue();
    assertThat(s.findDocument(doc).orElseThrow().displayName()).hasSize(200);
    assertThat(s.renameSupplementaryDocument(new DocumentId(UUID.randomUUID()), "x").error().code())
        .isEqualTo(JobSeekerProfileErrors.DOCUMENT_NOT_FOUND);
  }

  @Test
  void salaryRangeRules() {
    BigDecimal one = BigDecimal.ONE;
    BigDecimal minus = BigDecimal.ONE.negate();
    assertThat(new SalaryRange(null, null, null).isValid()).isTrue();
    assertThat(new SalaryRange(BigDecimal.ZERO, BigDecimal.ZERO, ILS).isValid()).isTrue();
    assertThat(new SalaryRange(one, one, ILS).isValid()).isTrue();
    assertThat(new SalaryRange(one, null, ILS).isValid()).isTrue();
    assertThat(new SalaryRange(null, one, ILS).isValid()).isTrue();
    assertThat(new SalaryRange(minus, one, ILS).isValid()).isFalse();
    assertThat(new SalaryRange(one, minus, ILS).isValid()).isFalse();
    assertThat(new SalaryRange(null, minus, ILS).isValid()).isFalse();
    assertThat(new SalaryRange(one, null, null).isValid()).isFalse();
    assertThat(new SalaryRange(null, one, null).isValid()).isFalse();
    assertThat(new SalaryRange(BigDecimal.TEN, one, ILS).isValid()).isFalse();
  }

  @Test
  void changePersonalKeepsGenderAndLanguageWhenNotGiven() {
    JobSeeker s = Seekers.active();
    s.changePersonal(new PersonName("Rana", "Odeh"), null, null);
    assertThat(s.gender()).isEqualTo(Gender.FEMALE);
    assertThat(s.preferredLanguage()).isEqualTo(Language.EN);
    s.changePersonal(new PersonName("Rana", "Odeh"), Gender.MALE, Language.AR);
    assertThat(s.gender()).isEqualTo(Gender.MALE);
    assertThat(s.preferredLanguage()).isEqualTo(Language.AR);
  }

  @Test
  void duplicateSkillCodesAreRejected() {
    JobSeeker s = Seekers.active();
    List<SkillEntry> twice =
        List.of(
            Seekers.skills().get(0),
            new SkillEntry(
                new SkillEntryId(UUID.randomUUID()),
                new SkillCode("JAVA"),
                SkillImportance.SECONDARY,
                SkillType.SOFT,
                SkillSource.MANUAL,
                false));
    assertThat(s.replaceSkills(twice).error().code())
        .isEqualTo(JobSeekerProfileErrors.FIELD_INVALID);
    assertThat(s.skillEntries()).isEmpty();
  }

  @Test
  void errorFactoriesCarryTheirCodeAndKind() {
    assertKind(
        JobSeekerProfileErrors.passwordPolicy(),
        JobSeekerProfileErrors.PASSWORD_POLICY,
        ErrorKind.VALIDATION);
    assertKind(
        JobSeekerProfileErrors.identityUnavailable(),
        JobSeekerProfileErrors.IDENTITY_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
    assertKind(
        JobSeekerProfileErrors.documentStoreUnavailable(),
        JobSeekerProfileErrors.DOCUMENT_STORE_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
    assertThat(new SkillCode("JAVA")).isNotNull();
  }

  private static void assertKind(Error e, String code, ErrorKind kind) {
    assertThat(e).isNotNull();
    assertThat(e.code()).isEqualTo(code);
    assertThat(e.kind()).isEqualTo(kind);
  }
}

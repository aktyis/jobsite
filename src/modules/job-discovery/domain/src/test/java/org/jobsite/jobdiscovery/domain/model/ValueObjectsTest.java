package org.jobsite.jobdiscovery.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.jobdiscovery.domain.Fx.*;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.junit.jupiter.api.Test;

class ValueObjectsTest {

  @Test
  void pageRequestBoundaries() {
    assertThat(new PageRequest(0, 1).isValid(50)).isTrue();
    assertThat(new PageRequest(0, 50).isValid(50)).isTrue();
    assertThat(new PageRequest(0, 51).isValid(50)).isFalse();
    assertThat(new PageRequest(0, 0).isValid(50)).isFalse();
    assertThat(new PageRequest(-1, 10).isValid(50)).isFalse();
    assertThat(new PageRequest(0, 10).isValid(50)).isTrue();
    assertThat(new PageRequest(3, 20).offset()).isEqualTo(60);
    assertThat(PageRequest.MIN_SIZE).isEqualTo(1);
  }

  @Test
  void pageMustEndInsideTheResultWindowAndNeverOverflow() {
    assertThat(new PageRequest(199, 50).isValid(50)).isTrue(); // ends at 10000
    assertThat(new PageRequest(200, 50).isValid(50)).isFalse(); // would end at 10050
    assertThat(new PageRequest(9999, 1).isValid(50)).isTrue();
    assertThat(new PageRequest(10000, 1).isValid(50)).isFalse();
    assertThat(new PageRequest(Integer.MAX_VALUE, 50).isValid(50)).isFalse();
    assertThat(new PageRequest(Integer.MAX_VALUE, 50).offset()).isEqualTo(Integer.MAX_VALUE * 50L);
    assertThat(PageRequest.MAX_WINDOW).isEqualTo(10_000);
  }

  @Test
  void savedSearchDocumentFingerprintIsStableAndSensitive() {
    var q =
        new IndexQuerySpec(
            List.of(new TermsFilter("a", List.of("x"))), List.of(new TextClause("k", 1.0)));
    var d1 =
        new SavedSearchQueryDocument(
            new SavedSearchId(java.util.UUID.nameUUIDFromBytes(new byte[] {1})),
            seeker(1),
            true,
            false,
            q);
    var d2 = new SavedSearchQueryDocument(d1.savedSearchId(), seeker(1), true, false, q);
    var d3 = new SavedSearchQueryDocument(d1.savedSearchId(), seeker(1), true, true, q);
    assertThat(d1.fingerprint()).isEqualTo(d2.fingerprint()).hasSize(64);
    assertThat(d1.fingerprint()).isNotEqualTo(d3.fingerprint());
  }

  @Test
  void postedWithinPeriods() {
    assertThat(PostedWithin.LAST_24_HOURS.period()).isEqualTo(Duration.ofHours(24));
    assertThat(PostedWithin.LAST_7_DAYS.period()).isEqualTo(Duration.ofDays(7));
    assertThat(PostedWithin.LAST_30_DAYS.period()).isEqualTo(Duration.ofDays(30));
  }

  @Test
  void expandedQueryFallbackIsDegradedLiteralIsNot() {
    ExpandedQuery f = ExpandedQuery.fallback("acc", Language.EN);
    assertThat(f.degraded()).isTrue();
    assertThat(f.terms()).containsExactly(new QueryTerm("acc", Language.EN, TermOrigin.EXACT, 1.0));
    ExpandedQuery l = ExpandedQuery.literal("acc", Language.AR);
    assertThat(l.degraded()).isFalse();
    assertThat(l.terms()).containsExactly(new QueryTerm("acc", Language.AR, TermOrigin.EXACT, 1.0));
    assertThat(l.relatedSkills()).isEmpty();
    assertThat(l.relatedOccupations()).isEmpty();
    ExpandedQuery n = new ExpandedQuery(null, null, null, false);
    assertThat(n.terms()).isEmpty();
  }

  @Test
  void queryTermRequiresTextAndOrigin() {
    assertThatThrownBy(() -> new QueryTerm(null, Language.EN, TermOrigin.EXACT, 1.0))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new QueryTerm("a", Language.EN, null, 1.0))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void criteriaWithMethods() {
    SearchCriteria c = keywords("a").withEducationLevel(new EducationLevel("BACHELOR", 3));
    assertThat(c.educationLevel().rank()).isEqualTo(3);
    assertThat(c.keywords()).isEqualTo("a");
    SearchCriteria d = c.withKeywords("b");
    assertThat(d.keywords()).isEqualTo("b");
    assertThat(d.educationLevel().code()).isEqualTo("BACHELOR");
    assertThat(d.locations()).isEmpty();
  }

  @Test
  void savedSearchIdAndViewers() {
    var id = new SavedSearchId(java.util.UUID.randomUUID());
    assertThat(id.toString()).isEqualTo(id.value().toString());
    assertThatThrownBy(() -> new SavedSearchId(null)).isInstanceOf(RuntimeException.class);
    assertThat(List.of(new GuestViewer(null))).hasSize(1);
    assertThatThrownBy(() -> new OtherUserViewer(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void alertSettingNeedsDelivery() {
    assertThatThrownBy(() -> new AlertSetting(true, null)).isInstanceOf(NullPointerException.class);
  }
}

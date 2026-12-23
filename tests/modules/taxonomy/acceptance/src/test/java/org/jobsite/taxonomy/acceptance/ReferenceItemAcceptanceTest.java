package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.JOB_SEEKER;

import java.util.List;
import java.util.Map;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ProposeAddReferenceItemCommand;
import org.jobsite.taxonomy.application.command.ProposeReferenceItemChangeCommand;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S7 — reference items and location data (ProposeAddReferenceItem,
 * ProposeReferenceItemChange; INV-07, INV-15; AC-01, 13, 16).
 */
@Tag("BC-02")
class ReferenceItemAcceptanceTest {

  private static final Map<String, String> GAZA = Map.of("region", "GAZA");
  private static final Map<String, String> WEST_BANK = Map.of("region", "WEST_BANK");

  private final TaxonomyHarness tax = new TaxonomyHarness();

  private ReferenceItemView item(ReferenceListKey key, String code) {
    return tax.reader.referenceList(key, true).orElseThrow().items().stream()
        .filter(i -> i.code().equals(code))
        .findFirst()
        .orElseThrow(() -> new AssertionError(key + " has no item " + code));
  }

  private void givenGazaPublished() {
    assertSuccess(
        tax.proposeReferenceItem(ReferenceListKey.GOVERNORATE, "PS-GZA", "غزة", "Gaza", 13, GAZA));
    tax.givenPublished();
    tax.events.clear();
  }

  @Test
  @DisplayName(
      "AC-BC02-01 AC-BC02-16 a GOVERNORATE item with a valid region is proposed, published as REFERENCE_ITEM ADDED <listKey>:<code>, and listed with its region")
  void addGovernorate() {
    assertSuccess(
        tax.proposeReferenceItem(
            ReferenceListKey.GOVERNORATE, "PS-NBS", "نابلس", "Nablus", 4, WEST_BANK));
    assertThat(
            tax.reader
                .referenceList(ReferenceListKey.GOVERNORATE, false)
                .map(ReferenceListView::items)
                .orElse(List.of()))
        .as("proposals are invisible to readers until published")
        .isEmpty();

    tax.givenPublished();

    ReferenceItemView nablus = item(ReferenceListKey.GOVERNORATE, "PS-NBS");
    assertThat(nablus.labelAr()).isEqualTo("نابلس");
    assertThat(nablus.labelEn()).isEqualTo("Nablus");
    assertThat(nablus.order()).isEqualTo(4);
    assertThat(nablus.attributes()).containsExactlyEntriesOf(WEST_BANK);
    assertThat(nablus.status()).isEqualTo(TaxonomyItemStatus.ACTIVE);
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class).get(0).changes())
        .containsExactly(
            new TaxonomyChange(
                TaxonomyItemType.REFERENCE_ITEM, "GOVERNORATE:PS-NBS", ChangeType.ADDED));
  }

  @Test
  @DisplayName(
      "AC-BC02-16 INV-BC02-15 a GOVERNORATE without region, with region SINAI or with an undeclared attribute fails TAXONOMY_ATTRIBUTE_INVALID")
  void governorateRegionRequired() {
    assertFailure(
        tax.proposeReferenceItem(ReferenceListKey.GOVERNORATE, "PS-X1", "س", "X", 20, Map.of()),
        "TAXONOMY_ATTRIBUTE_INVALID");
    assertFailure(
        tax.proposeReferenceItem(
            ReferenceListKey.GOVERNORATE, "PS-X2", "س", "X", 21, Map.of("region", "SINAI")),
        "TAXONOMY_ATTRIBUTE_INVALID");
    assertFailure(
        tax.proposeReferenceItem(
            ReferenceListKey.GOVERNORATE,
            "PS-X3",
            "س",
            "X",
            22,
            Map.of("region", "GAZA", "capital", "yes")),
        "TAXONOMY_ATTRIBUTE_INVALID");
  }

  @Test
  @DisplayName(
      "AC-BC02-16 INV-BC02-15 an attribute on a list that declares none (INDUSTRY region=GAZA) fails TAXONOMY_ATTRIBUTE_INVALID")
  void undeclaredAttribute() {
    assertFailure(
        tax.proposeReferenceItem(ReferenceListKey.INDUSTRY, "IND-IT", "تقنية", "IT", 1, GAZA),
        "TAXONOMY_ATTRIBUTE_INVALID");
    assertSuccess(
        tax.proposeReferenceItem(ReferenceListKey.INDUSTRY, "IND-IT", "تقنية", "IT", 1, Map.of()));
  }

  @Test
  @DisplayName(
      "AC-BC02-01 reference items need a valid code, both labels and a code unique within the list")
  void referenceItemValidation() {
    assertFailure(
        tax.proposeReferenceItem(ReferenceListKey.INDUSTRY, "bad code!", "أ", "A", 1, Map.of()),
        "TAXONOMY_INVALID_CODE");
    assertFailure(
        tax.proposeReferenceItem(ReferenceListKey.INDUSTRY, "IND-A", "", "A", 1, Map.of()),
        "TAXONOMY_LABEL_REQUIRED");
    assertSuccess(
        tax.proposeReferenceItem(ReferenceListKey.INDUSTRY, "IND-A", "أ", "A", 1, Map.of()));
    tax.givenPublished();

    assertFailure(
        tax.proposeReferenceItem(ReferenceListKey.INDUSTRY, "IND-A", "أ", "A", 2, Map.of()),
        "TAXONOMY_CODE_ALREADY_EXISTS");
    assertSuccess(
        tax.proposeReferenceItem(ReferenceListKey.COMPANY_SIZE, "IND-A", "أ", "A", 1, Map.of()));
  }

  @Test
  @DisplayName(
      "T-BC02-A13 AC-BC02-16 ProposeReferenceItemChange(GOVERNORATE, PS-GZA, null, {region: GAZA}) and (…, order 20) are published as RENAMED, the order is updated")
  void referenceItemChange() {
    givenGazaPublished();

    assertSuccess(
        tax.bus.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.GOVERNORATE, "PS-GZA", null, GAZA, ADMIN)));
    tax.givenPublished();
    assertSuccess(
        tax.bus.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.GOVERNORATE, "PS-GZA", 20, null, ADMIN)));
    tax.givenPublished();

    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class))
        .hasSize(2)
        .allSatisfy(e ->
            assertThat(e.changes())
                .containsExactly(
                    new TaxonomyChange(
                        TaxonomyItemType.REFERENCE_ITEM,
                        "GOVERNORATE:PS-GZA",
                        ChangeType.RENAMED)));
    ReferenceItemView gaza = item(ReferenceListKey.GOVERNORATE, "PS-GZA");
    assertThat(gaza.order()).isEqualTo(20);
    assertThat(gaza.attributes()).containsExactlyEntriesOf(GAZA);
    assertThat(gaza.labelEn()).isEqualTo("Gaza");
  }

  @Test
  @DisplayName(
      "AC-BC02-16 ProposeReferenceItemChange to an invalid region fails TAXONOMY_ATTRIBUTE_INVALID")
  void referenceItemChangeInvalidRegion() {
    givenGazaPublished();

    assertFailure(
        tax.bus.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.GOVERNORATE, "PS-GZA", null, Map.of("region", "SINAI"), ADMIN)),
        "TAXONOMY_ATTRIBUTE_INVALID");
  }

  @Test
  @DisplayName(
      "AC-BC02-03 ProposeReferenceItemChange of an unknown item fails TAXONOMY_ITEM_NOT_FOUND")
  void referenceItemChangeUnknown() {
    assertFailure(
        tax.bus.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.GOVERNORATE, "PS-XXX", 3, null, ADMIN)),
        "TAXONOMY_ITEM_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "AC-BC02-13 INV-BC02-07 an ordered list (EDUCATION_LEVEL) rejects a second ACTIVE item with the same order (TAXONOMY_ORDER_INVALID)")
  void orderedListDistinctOrders() {
    assertSuccess(
        tax.proposeReferenceItem(
            ReferenceListKey.EDUCATION_LEVEL, "BACHELOR", "بكالوريوس", "Bachelor", 1, Map.of()));
    assertSuccess(
        tax.proposeReferenceItem(
            ReferenceListKey.EDUCATION_LEVEL, "MASTER", "ماجستير", "Master", 2, Map.of()));
    tax.givenPublished();

    assertFailure(
        tax.proposeReferenceItem(
            ReferenceListKey.EDUCATION_LEVEL, "DIPLOMA", "دبلوم", "Diploma", 2, Map.of()),
        "TAXONOMY_ORDER_INVALID");
    assertFailure(
        tax.bus.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.EDUCATION_LEVEL, "MASTER", 1, null, ADMIN)),
        "TAXONOMY_ORDER_INVALID");

    ReferenceListView list =
        tax.reader.referenceList(ReferenceListKey.EDUCATION_LEVEL, false).orElseThrow();
    assertThat(list.ordered()).isTrue();
    assertThat(list.items())
        .extracting(ReferenceItemView::code, ReferenceItemView::order)
        .containsExactlyInAnyOrder(tuple("BACHELOR", 1), tuple("MASTER", 2));
  }

  @Test
  @DisplayName(
      "AC-BC02-13 INV-BC02-07 two proposals in one draft cannot take the same order of an ordered list")
  void orderedListDraftConflict() {
    assertSuccess(
        tax.proposeReferenceItem(
            ReferenceListKey.COMPANY_SIZE, "SIZE-S", "صغيرة", "Small", 1, Map.of()));

    assertFailure(
        tax.proposeReferenceItem(
            ReferenceListKey.COMPANY_SIZE, "SIZE-M", "متوسطة", "Medium", 1, Map.of()),
        "TAXONOMY_ORDER_INVALID");
  }

  @Test
  @DisplayName("AC-BC02-13 an unordered list (INDUSTRY) accepts equal order values")
  void unorderedListAllowsEqualOrders() {
    assertSuccess(
        tax.proposeReferenceItem(ReferenceListKey.INDUSTRY, "IND-A", "أ", "A", 1, Map.of()));
    assertSuccess(
        tax.proposeReferenceItem(ReferenceListKey.INDUSTRY, "IND-B", "ب", "B", 1, Map.of()));
    tax.givenPublished();

    assertThat(tax.reader.referenceList(ReferenceListKey.INDUSTRY, false).orElseThrow().ordered())
        .isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC02-10 ProposeAddReferenceItem and ProposeReferenceItemChange by a JOB_SEEKER fail TAXONOMY_FORBIDDEN")
  void forbidden() {
    givenGazaPublished();

    assertFailure(
        tax.bus.send(
            new ProposeAddReferenceItemCommand(
                ReferenceListKey.INDUSTRY, "IND-A", "أ", "A", 1, Map.of(), JOB_SEEKER)),
        "TAXONOMY_FORBIDDEN");
    assertFailure(
        tax.bus.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.GOVERNORATE, "PS-GZA", 20, null, JOB_SEEKER)),
        "TAXONOMY_FORBIDDEN");
  }
}

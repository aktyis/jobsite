package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;

import java.util.List;
import java.util.Map;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ProposeRenameCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.application.query.ExportTaxonomyCsv;
import org.jobsite.taxonomy.application.query.GetReferenceList;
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
 * Mutation-kill test T2 (build/reviews/BC-02.mutation.md): rename and retire of reference items
 * (INV-04, INV-05, AC-03, AC-04, AC-13, AC-19). Since G-W1-BC02-REPLACEDBY a reference-item retire
 * takes no {@code replacedBy} (any non-blank value fails TAXONOMY_REPLACEMENT_INVALID, AC-BC02-21;
 * replaces P3-BC02-MUT-D2 "validated, not stored").
 */
@Tag("BC-02")
class ReferenceListMutationTest {

  private static final ReferenceListKey EDU = ReferenceListKey.EDUCATION_LEVEL;

  private final TaxonomyHarness tax = new TaxonomyHarness();

  /** Proposed out of rank order (4, 1, 3, 2), so that list order must come from {@code order}. */
  private void givenEducationLevelsPublished() {
    assertSuccess(tax.proposeReferenceItem(EDU, "MASTER", "ماجستير", "Master", 4, Map.of()));
    assertSuccess(tax.proposeReferenceItem(EDU, "SECONDARY", "ثانوي", "Secondary", 1, Map.of()));
    assertSuccess(tax.proposeReferenceItem(EDU, "BACHELOR", "بكالوريوس", "Bachelor", 3, Map.of()));
    assertSuccess(tax.proposeReferenceItem(EDU, "DIPLOMA", "دبلوم", "Diploma", 2, Map.of()));
    tax.givenPublished();
    tax.events.clear();
  }

  private ReferenceListView list(boolean includeRetired) {
    return assertSuccess(tax.bus.ask(new GetReferenceList(EDU, includeRetired)));
  }

  private List<String> export(boolean includeRetired) {
    String csv =
        assertSuccess(
            tax.bus.ask(
                new ExportTaxonomyCsv(TaxonomyItemType.REFERENCE_ITEM, EDU, includeRetired)));
    String text = csv.startsWith("﻿") ? csv.substring(1) : csv;
    return text.lines().filter(l -> !l.isBlank()).toList();
  }

  @Test
  @DisplayName(
      "T2 AC-BC02-03 AC-BC02-04 AC-BC02-13 INV-BC02-05 reference items are renamed and retired; lists are ordered by order and hide RETIRED items unless asked")
  void renameAndRetireReferenceItems() {
    givenEducationLevelsPublished();
    assertThat(list(false).items())
        .extracting(ReferenceItemView::code)
        .containsExactly("SECONDARY", "DIPLOMA", "BACHELOR", "MASTER");

    assertSuccess(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.REFERENCE_ITEM,
                "EDUCATION_LEVEL:MASTER",
                "ماجستير مهني",
                "Professional master",
                ADMIN)));
    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(
                TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:DIPLOMA", null, ADMIN)));
    tax.givenPublished();

    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class))
        .singleElement()
        .satisfies(e ->
            assertThat(e.changes())
                .containsExactly(
                    new TaxonomyChange(
                        TaxonomyItemType.REFERENCE_ITEM,
                        "EDUCATION_LEVEL:MASTER",
                        ChangeType.RENAMED),
                    new TaxonomyChange(
                        TaxonomyItemType.REFERENCE_ITEM,
                        "EDUCATION_LEVEL:DIPLOMA",
                        ChangeType.RETIRED)));

    ReferenceListView active = list(false);
    assertThat(active.ordered()).isTrue();
    assertThat(active.items())
        .extracting(ReferenceItemView::code, ReferenceItemView::order)
        .containsExactly(tuple("SECONDARY", 1), tuple("BACHELOR", 3), tuple("MASTER", 4));
    assertThat(active.items())
        .filteredOn(i -> i.code().equals("MASTER"))
        .singleElement()
        .satisfies(m -> {
          assertThat(m.labelAr()).isEqualTo("ماجستير مهني");
          assertThat(m.labelEn()).isEqualTo("Professional master");
          assertThat(m.order()).isEqualTo(4);
        });

    assertThat(list(true).items())
        .extracting(ReferenceItemView::code, ReferenceItemView::status)
        .containsExactly(
            tuple("SECONDARY", TaxonomyItemStatus.ACTIVE),
            tuple("DIPLOMA", TaxonomyItemStatus.RETIRED),
            tuple("BACHELOR", TaxonomyItemStatus.ACTIVE),
            tuple("MASTER", TaxonomyItemStatus.ACTIVE));
    assertThat(list(true).items())
        .filteredOn(i -> i.code().equals("DIPLOMA"))
        .singleElement()
        .satisfies(d -> {
          assertThat(d.labelEn()).as("a retired item keeps its labels").isEqualTo("Diploma");
          assertThat(d.labelAr()).isEqualTo("دبلوم");
        });
  }

  @Test
  @DisplayName(
      "T2 AC-BC02-09 INV-BC02-05 the reference-list export omits a RETIRED item by default and lists it with includeRetired")
  void exportHidesRetiredReferenceItem() {
    givenEducationLevelsPublished();
    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(
                TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:DIPLOMA", null, ADMIN)));
    tax.givenPublished();

    List<String> active = export(false);
    List<String> all = export(true);

    assertThat(active).hasSize(4);
    assertThat(active).noneSatisfy(l -> assertThat(l).startsWith("DIPLOMA,"));
    assertThat(all).hasSize(5);
    assertThat(all)
        .filteredOn(l -> l.startsWith("DIPLOMA,"))
        .singleElement()
        .satisfies(l -> assertThat(l).contains(",RETIRED"));
  }

  @Test
  @DisplayName(
      "T2 INV-BC02-04 retiring a reference item with an unknown replacement fails TAXONOMY_REPLACEMENT_INVALID")
  void unknownReferenceReplacement() {
    givenEducationLevelsPublished();

    assertFailure(
        tax.bus.send(
            new ProposeRetireCommand(
                TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:DIPLOMA", "UNKNOWN", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }
}

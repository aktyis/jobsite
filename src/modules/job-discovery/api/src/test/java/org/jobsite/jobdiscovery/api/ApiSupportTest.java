package org.jobsite.jobdiscovery.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.api.dto.SearchCriteriaRequest;
import org.jobsite.jobdiscovery.application.command.RecordJobSearched;
import org.jobsite.jobdiscovery.application.command.RecordJobViewed;
import org.jobsite.jobdiscovery.domain.model.GuestViewer;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.junit.jupiter.api.Test;

class ApiSupportTest {

  private static SearchCriteriaRequest req(
      String keywords, String contract, String posted, String deadline, String edu) {
    return new SearchCriteriaRequest(
        keywords,
        List.of("PS-RBH", " "),
        List.of("FIN"),
        new BigDecimal("100"),
        new BigDecimal("200"),
        contract == null ? null : List.of(contract),
        posted,
        deadline,
        List.of("S1"),
        edu,
        List.of("T1"),
        1,
        5);
  }

  @Test
  void validRequestMapsEveryField() {
    SearchCriteria c =
        CriteriaMapper.toCriteria(
                req(" acc ", "FULL_TIME", "LAST_7_DAYS", "2027-01-01", "BACHELOR"))
            .value();
    assertThat(c.keywords()).isEqualTo(" acc ");
    assertThat(c.locations()).hasSize(1);
    assertThat(c.salaryRange().min()).isEqualByComparingTo("100");
    assertThat(c.contractTypes()).hasSize(1);
    assertThat(c.postedWithin()).isEqualTo(PostedWithin.LAST_7_DAYS);
    assertThat(c.deadlineBefore()).hasToString("2027-01-01");
    assertThat(c.skills()).hasSize(1);
    assertThat(c.educationLevel().code()).isEqualTo("BACHELOR");
    assertThat(c.educationLevel().rank()).isZero();
    assertThat(c.trainings()).hasSize(1);
    assertThat(c.experienceRange().maxYears()).isEqualTo(5);
    assertThat(c.sectors()).containsExactly("FIN");
  }

  @Test
  void malformedValuesAreInvalidCriteria() {
    for (var bad :
        List.of(
            req("a", "NOPE", null, null, null),
            req("a", null, "LAST_CENTURY", null, null),
            req("a", null, null, "not-a-date", null),
            new SearchCriteriaRequest(
                "a",
                null,
                null,
                new BigDecimal("5"),
                new BigDecimal("1"),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null),
            new SearchCriteriaRequest(
                "a", null, null, null, null, null, null, null, null, null, null, 9, 1))) {
      var r = CriteriaMapper.toCriteria(bad);
      assertThat(r.isFailure()).isTrue();
      assertThat(r.error().code()).isEqualTo("JOB_DISCOVERY_INVALID_CRITERIA");
    }
  }

  @Test
  void nullRequestIsEmptyCriteriaAndBlanksAreAbsent() {
    assertThat(CriteriaMapper.toCriteria(null).value().isEmpty()).isTrue();
    var blank =
        new SearchCriteriaRequest(
            " ", List.of(), null, null, null, List.of(), " ", " ", null, " ", null, null, null);
    assertThat(CriteriaMapper.toCriteria(blank).value().isEmpty())
        .isFalse(); // keywords kept for the validator
  }

  @Test
  void activeFiltersListOnlyActiveOnesWithParameterNames() {
    SearchCriteria c =
        CriteriaMapper.toCriteria(req("acc", "FULL_TIME", "LAST_7_DAYS", "2027-01-01", "BACHELOR"))
            .value();
    var m = CriteriaMapper.activeFilters(c);
    assertThat(m.keySet())
        .containsExactly(
            "keywords",
            "governorates",
            "sectors",
            "salaryMin",
            "salaryMax",
            "contractTypes",
            "postedWithin",
            "deadlineBefore",
            "skills",
            "educationLevel",
            "trainings",
            "experienceMin",
            "experienceMax");
    assertThat(CriteriaMapper.activeFilters(CriteriaMapper.toCriteria(null).value())).isEmpty();
  }

  private abstract static class Bus implements CommandBus {
    @Override
    public <R> Result<R> send(
        Command<R> command, org.jobsite.buildingblocks.application.MessageContext context) {
      return send(command);
    }
  }

  @Test
  void activityEmitterSwallowsFailuresAndExceptions() {
    List<Object> sent = new ArrayList<>();
    CommandBus ok =
        new Bus() {
          @Override
          @SuppressWarnings("unchecked")
          public <R> Result<R> send(Command<R> command) {
            sent.add(command);
            return (Result<R>) Result.success();
          }
        };
    var e = new ActivityEmitter(ok);
    var viewer = new GuestViewer(UUID.randomUUID());
    e.searched(viewer, CriteriaMapper.toCriteria(null).value(), 3);
    e.viewed(viewer, new JobPostingId(UUID.randomUUID()));
    assertThat(sent).hasSize(2);
    assertThat(sent.get(0)).isInstanceOf(RecordJobSearched.class);
    assertThat(((RecordJobSearched) sent.get(0)).resultCount()).isEqualTo(3);
    assertThat(sent.get(1)).isInstanceOf(RecordJobViewed.class);
    CommandBus boom =
        new Bus() {
          @Override
          public <R> Result<R> send(Command<R> command) {
            throw new IllegalStateException("outbox down");
          }
        };
    new ActivityEmitter(boom).viewed(viewer, new JobPostingId(UUID.randomUUID()));
    new ActivityEmitter(boom)
        .searched(viewer, CriteriaMapper.toCriteria(null).value(), Integer.MAX_VALUE + 5L);
  }
}

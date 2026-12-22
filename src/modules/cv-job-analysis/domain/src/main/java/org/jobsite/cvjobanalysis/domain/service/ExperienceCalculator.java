package org.jobsite.cvjobanalysis.domain.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.cvjobanalysis.domain.model.ExperiencePeriod;
import org.jobsite.cvjobanalysis.domain.model.ExperienceSummary;

/** Sums experience: overlapping periods count once, open end means now, unknown stays unknown. */
public final class ExperienceCalculator {

  /** Result: the summary (empty if no valid period) and the periods that were ignored. */
  public record Summary(Optional<ExperienceSummary> summary, List<ExperiencePeriod> invalid) {}

  public Summary summarize(List<ExperiencePeriod> periods, Instant now) {
    YearMonth current = YearMonth.from(LocalDate.ofInstant(now, ZoneOffset.UTC));
    List<ExperiencePeriod> valid = new ArrayList<>();
    List<ExperiencePeriod> invalid = new ArrayList<>();
    for (ExperiencePeriod p : periods) {
      YearMonth end = p.to() == null ? current : p.to();
      if (end.isBefore(p.from())) {
        invalid.add(p);
      } else {
        valid.add(p);
      }
    }
    if (valid.isEmpty()) {
      return new Summary(Optional.empty(), invalid);
    }
    int total = months(valid, current);
    Map<OccupationCode, List<ExperiencePeriod>> byOccupation = new LinkedHashMap<>();
    for (ExperiencePeriod p : valid) {
      if (p.occupation() != null) {
        byOccupation.computeIfAbsent(p.occupation(), k -> new ArrayList<>()).add(p);
      }
    }
    Map<OccupationCode, Integer> years = new LinkedHashMap<>();
    byOccupation.forEach((k, v) -> years.put(k, Math.min(months(v, current) / 12, total / 12)));
    return new Summary(Optional.of(new ExperienceSummary(total / 12, years)), invalid);
  }

  /** Months covered by the union of the periods (end month inclusive). */
  private static int months(List<ExperiencePeriod> periods, YearMonth current) {
    List<ExperiencePeriod> sorted =
        periods.stream().sorted(Comparator.comparing(ExperiencePeriod::from)).toList();
    int total = 0;
    YearMonth from = null;
    YearMonth to = null;
    for (ExperiencePeriod p : sorted) {
      YearMonth end = p.to() == null ? current : p.to();
      if (from == null) {
        from = p.from();
        to = end;
      } else if (!p.from().isAfter(to)) {
        to = to.isAfter(end) ? to : end;
      } else {
        total += span(from, to);
        from = p.from();
        to = end;
      }
    }
    return total + span(from, to);
  }

  private static int span(YearMonth from, YearMonth to) {
    return (int) java.time.temporal.ChronoUnit.MONTHS.between(from, to) + 1;
  }
}

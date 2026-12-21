package org.jobsite.jobseekerprofile.application.command;

import java.util.Comparator;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobPreferencesChanged;
import org.jobsite.jobseekerprofile.contracts.events.LocationPayload;
import org.jobsite.jobseekerprofile.contracts.events.PreferencesPayload;
import org.jobsite.jobseekerprofile.contracts.events.SalaryRangePayload;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.ReferenceList;
import org.jobsite.jobseekerprofile.domain.model.SalaryRange;
import org.jobsite.jobseekerprofile.domain.port.TaxonomyReader;

/** Handles {@link SetJobPreferencesCommand}. */
public final class SetJobPreferencesHandler
    implements CommandHandler<SetJobPreferencesCommand, Void> {

  private final Seekers seekers;
  private final TaxonomyReader taxonomy;
  private final EventPublisher events;

  public SetJobPreferencesHandler(Seekers seekers, TaxonomyReader taxonomy, EventPublisher events) {
    this.seekers = seekers;
    this.taxonomy = taxonomy;
    this.events = events;
  }

  @Override
  public Class<SetJobPreferencesCommand> commandType() {
    return SetJobPreferencesCommand.class;
  }

  @Override
  public Result<Void> handle(SetJobPreferencesCommand c) {
    JobPreference p = c.preferences() == null ? JobPreference.empty() : c.preferences();
    for (String industry : p.industryCodes()) {
      if (industry == null || !taxonomy.referenceValueExists(ReferenceList.INDUSTRY, industry)) {
        return Result.failure(JobSeekerProfileErrors.fieldInvalid());
      }
    }
    Result<Void> r = seekers.change(c.jobSeekerId(), s -> s.setPreferences(p));
    if (r.isSuccess()) {
      events.publish(new JobPreferencesChanged(c.jobSeekerId(), payload(p)));
    }
    return r;
  }

  /** The #6 payload: names sorted, {@code null} salary range when absent. */
  static PreferencesPayload payload(JobPreference p) {
    SalaryRange s = p.salaryRange();
    return new PreferencesPayload(
        p.jobTypes().stream().map(Enum::name).sorted().toList(),
        p.industryCodes().stream().sorted().toList(),
        p.locations().stream()
            .map(l -> new LocationPayload(l.governorateCode(), l.localityCode()))
            .sorted(
                Comparator.comparing(LocationPayload::governorate)
                    .thenComparing(
                        LocationPayload::locality,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
            .toList(),
        s == null
            ? null
            : new SalaryRangePayload(
                s.min(), s.max(), s.currency() == null ? null : s.currency().getCurrencyCode()),
        p.workArrangements().stream().map(Enum::name).sorted().toList());
  }
}

package org.jobsite.jobdiscovery.integration.support;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;

/** Fake of the BC-07 {@link JobPostingReader}: the current truth of each posting. */
public final class FakeUpstreamJobPostingReader implements JobPostingReader {

  private final Map<JobPostingId, JobPostingView> views = new ConcurrentHashMap<>();
  private final Map<JobPostingId, String> jsonLd = new ConcurrentHashMap<>();

  public void put(JobPostingView view) {
    views.put(view.jobPostingId(), view);
  }

  public void putJsonLd(JobPostingId id, String json) {
    jsonLd.put(id, json);
  }

  public void reset() {
    views.clear();
    jsonLd.clear();
  }

  @Override
  public Optional<JobPostingView> findById(JobPostingId id) {
    return Optional.ofNullable(views.get(id));
  }

  @Override
  public Optional<String> findSchemaOrgJsonLd(JobPostingId id) {
    return Optional.ofNullable(jsonLd.get(id));
  }

  /** A fluent posting view: ACTIVE, PUBLIC, an employer posting in Ramallah. */
  public static final class Builder {
    private final JobPostingId id;
    private String status = "ACTIVE";
    private String visibility = "PUBLIC";
    private String sourceType = "EMPLOYER";
    private EmployerId employer = new EmployerId(java.util.UUID.randomUUID());
    private String sourceName;
    private URI backlink;
    private String title = "Job";
    private String summary = "Role description";
    private List<String> skills = List.of();
    private String contractType = "FULL_TIME";
    private String governorate = "PS-RBH";
    private String locality;
    private Instant publishedAt = Instant.now();
    private LocalDate deadline = LocalDate.now().plusDays(30);

    public Builder(JobPostingId id) {
      this.id = id;
    }

    public Builder status(String v) {
      status = v;
      return this;
    }

    public Builder visibility(String v) {
      visibility = v;
      return this;
    }

    public Builder employer(EmployerId v) {
      employer = v;
      return this;
    }

    public Builder partner(String name, String backlinkUrl) {
      sourceType = "PARTNER";
      employer = null;
      sourceName = name;
      backlink = URI.create(backlinkUrl);
      return this;
    }

    public Builder title(String v) {
      title = v;
      return this;
    }

    public Builder summary(String v) {
      summary = v;
      return this;
    }

    public Builder skills(String... v) {
      skills = List.of(v);
      return this;
    }

    public Builder contractType(String v) {
      contractType = v;
      return this;
    }

    public Builder governorate(String v) {
      governorate = v;
      return this;
    }

    public Builder locality(String v) {
      locality = v;
      return this;
    }

    public Builder publishedAt(Instant v) {
      publishedAt = v;
      return this;
    }

    public Builder deadline(LocalDate v) {
      deadline = v;
      return this;
    }

    public JobPostingView build() {
      return new JobPostingView(
          id,
          status,
          sourceType,
          employer,
          null,
          null,
          sourceName,
          backlink,
          title,
          "EN",
          summary,
          "EN",
          null,
          skills.stream().map(c -> new RequiredSkillView(c, "REQUIRED")).toList(),
          contractType,
          null,
          null,
          null,
          "PHYSICAL",
          governorate,
          locality,
          null,
          1,
          List.of(),
          (BigDecimal) null,
          null,
          null,
          deadline,
          false,
          visibility,
          null,
          null,
          publishedAt,
          "ACTIVE".equals(status) && "PUBLIC".equals(visibility));
    }
  }
}

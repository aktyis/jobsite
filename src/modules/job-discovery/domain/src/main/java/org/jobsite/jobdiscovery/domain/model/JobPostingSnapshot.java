package org.jobsite.jobdiscovery.domain.model;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** What the BC-07 reader tells about a posting (current truth). */
public record JobPostingSnapshot(
    JobPostingId jobPostingId,
    String status,
    String visibility,
    String sourceType,
    EmployerId employerId,
    String sourceName,
    URI backlinkUrl,
    String title,
    String titleLanguage,
    String summary,
    String occupationCode,
    List<String> skillCodes,
    String contractType,
    String educationLevel,
    Integer experienceMin,
    Integer experienceMax,
    String workArrangement,
    String governorate,
    String locality,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String salaryCurrency,
    LocalDate deadline,
    Instant publishedAt) {

  public JobPostingSnapshot {
    skillCodes = skillCodes == null ? List.of() : List.copyOf(skillCodes);
  }
}

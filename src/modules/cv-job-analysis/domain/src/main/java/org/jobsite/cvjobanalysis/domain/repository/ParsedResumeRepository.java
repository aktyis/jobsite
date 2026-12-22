package org.jobsite.cvjobanalysis.domain.repository;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;

/** Store of {@link ParsedResume}. */
public interface ParsedResumeRepository {
  Optional<ParsedResume> findById(ParsedResumeId id);

  Optional<ParsedResume> findByResumeId(ResumeId resumeId);

  void save(ParsedResume resume);

  /** Deletes all parses of the seeker with their fields; returns the number of parses. */
  int deleteAllForSeeker(JobSeekerId seeker);
}

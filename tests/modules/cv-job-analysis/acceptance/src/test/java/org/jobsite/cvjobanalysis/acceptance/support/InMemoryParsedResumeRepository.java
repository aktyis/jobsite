package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.cvjobanalysis.domain.repository.ParsedResumeRepository;

/** In-memory {@link ParsedResumeRepository}; the aggregate instances are kept as saved. */
public final class InMemoryParsedResumeRepository implements ParsedResumeRepository, Snapshottable {

  private Map<ParsedResumeId, ParsedResume> rows = new LinkedHashMap<>();

  @Override
  public Optional<ParsedResume> findById(ParsedResumeId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public Optional<ParsedResume> findByResumeId(ResumeId resumeId) {
    return rows.values().stream().filter(p -> p.resumeId().equals(resumeId)).findFirst();
  }

  @Override
  public void save(ParsedResume resume) {
    rows.put(resume.id(), resume);
  }

  @Override
  public int deleteAllForSeeker(JobSeekerId seeker) {
    int before = rows.size();
    rows.values().removeIf(p -> p.jobSeekerId().equals(seeker));
    return before - rows.size();
  }

  // -------------------------------------------------------------- read-back for tests

  public List<ParsedResume> all() {
    return new ArrayList<>(rows.values());
  }

  public List<ParsedResume> forSeeker(JobSeekerId seeker) {
    return rows.values().stream().filter(p -> p.jobSeekerId().equals(seeker)).toList();
  }

  @Override
  public Object snapshot() {
    return new LinkedHashMap<>(rows);
  }

  @Override
  @SuppressWarnings("unchecked") // the snapshot is the map made by snapshot()
  public void restore(Object snapshot) {
    rows = new LinkedHashMap<>((Map<ParsedResumeId, ParsedResume>) snapshot);
  }
}

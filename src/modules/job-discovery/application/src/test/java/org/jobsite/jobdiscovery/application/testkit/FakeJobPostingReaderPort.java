package org.jobsite.jobdiscovery.application.testkit;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.JobPostingSnapshot;
import org.jobsite.jobdiscovery.domain.port.JobPostingReaderPort;

/** BC-07 reader fake: the current truth of each posting; can be made to fail. */
public final class FakeJobPostingReaderPort implements JobPostingReaderPort {

  private final Map<JobPostingId, JobPostingSnapshot> postings = new HashMap<>();
  private final Map<JobPostingId, String> jsonLd = new HashMap<>();
  private boolean down;
  private int reads;

  public void put(JobPostingSnapshot snapshot) {
    postings.put(snapshot.jobPostingId(), snapshot);
  }

  public void putJsonLd(JobPostingId id, String json) {
    jsonLd.put(id, json);
  }

  public void remove(JobPostingId id) {
    postings.remove(id);
  }

  public void down(boolean value) {
    down = value;
  }

  public int reads() {
    return reads;
  }

  @Override
  public Optional<JobPostingSnapshot> findById(JobPostingId id) {
    reads++;
    if (down) {
      throw new IllegalStateException("BC-07 is down (test)");
    }
    return Optional.ofNullable(postings.get(id));
  }

  @Override
  public Optional<String> findSchemaOrgJsonLd(JobPostingId id) {
    reads++;
    if (down) {
      throw new IllegalStateException("BC-07 is down (test)");
    }
    return Optional.ofNullable(jsonLd.get(id));
  }
}

package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.cvjobanalysis.domain.port.JobPostingReader;
import org.jobsite.cvjobanalysis.domain.port.PostingData;

/** Port fake of the BC-07 read: unknown postings answer {@code Optional.empty()}. */
public final class FakeJobPostingReader implements JobPostingReader {

  private final Map<JobPostingId, PostingData> postings = new HashMap<>();
  private int calls;

  /** Stores (or replaces) the posting as the reader will now show it. */
  public FakeJobPostingReader posting(PostingData data) {
    postings.put(data.id(), data);
    return this;
  }

  public int calls() {
    return calls;
  }

  @Override
  public Result<Optional<PostingData>> findById(JobPostingId id) {
    calls++;
    return Result.success(Optional.ofNullable(postings.get(id)));
  }
}

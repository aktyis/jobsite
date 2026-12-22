package org.jobsite.matching.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;

/** Matches by (seeker, job). */
public interface MatchRepository {

  Optional<Match> findById(MatchId id);

  List<Match> findBySeeker(JobSeekerId seeker);

  List<Match> findByJob(JobPostingId job);

  /** ABOVE_THRESHOLD, best score first, then job id ascending. */
  List<Match> findAboveThresholdBySeeker(JobSeekerId seeker, int limit);

  /** ABOVE_THRESHOLD, best score first, then seeker id ascending. */
  List<Match> findAboveThresholdByJob(JobPostingId job, int offset, int limit);

  /** Scores of the non-withdrawn matches among {@code jobs}. */
  Map<JobPostingId, Integer> findScores(JobSeekerId seeker, Collection<JobPostingId> jobs);

  /** The existing matches of {@code seeker} among {@code jobs}, in any order. */
  default List<Match> findBySeekerAndJobs(JobSeekerId seeker, Collection<JobPostingId> jobs) {
    return jobs.stream()
        .map(j -> findById(new MatchId(seeker, j)))
        .flatMap(Optional::stream)
        .toList();
  }

  /** The existing matches of {@code job} among {@code seekers}, in any order. */
  default List<Match> findByJobAndSeekers(JobPostingId job, Collection<JobSeekerId> seekers) {
    return seekers.stream()
        .map(s -> findById(new MatchId(s, job)))
        .flatMap(Optional::stream)
        .toList();
  }

  /** One chunk of at most 200 matches in one transaction. */
  void saveAll(Collection<Match> matches);

  int deleteBySeeker(JobSeekerId seeker);
}

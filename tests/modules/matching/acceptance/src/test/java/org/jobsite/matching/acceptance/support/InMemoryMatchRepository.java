package org.jobsite.matching.acceptance.support;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.repository.MatchRepository;

/**
 * Matches by id. Query order: score descending, then the other id ascending. {@code findScores}
 * leaves out WITHDRAWN matches (seam TS-8). {@code saveAll} asserts the 200-row chunk bound of
 * package §9.1 and records the size of every call.
 */
public final class InMemoryMatchRepository extends MapStore<MatchId, Match>
    implements MatchRepository {

  private List<Integer> chunkSizes = new ArrayList<>();

  public List<Integer> saveAllSizes() {
    return List.copyOf(chunkSizes);
  }

  public Collection<Match> all() {
    return List.copyOf(rows.values());
  }

  public long count(JobSeekerId seeker) {
    return rows.keySet().stream().filter(k -> k.jobSeekerId().equals(seeker)).count();
  }

  @Override
  public Optional<Match> findById(MatchId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public List<Match> findBySeeker(JobSeekerId seeker) {
    return rows.values().stream().filter(m -> m.id().jobSeekerId().equals(seeker)).toList();
  }

  @Override
  public List<Match> findByJob(JobPostingId job) {
    return rows.values().stream().filter(m -> m.id().jobPostingId().equals(job)).toList();
  }

  private static String key(JobPostingId id) {
    return id.value().toString();
  }

  private static String key(JobSeekerId id) {
    return id.value().toString();
  }

  @Override
  public List<Match> findAboveThresholdBySeeker(JobSeekerId seeker, int limit) {
    return findBySeeker(seeker).stream()
        .filter(m -> m.state() == MatchState.ABOVE_THRESHOLD)
        .sorted(
            Comparator.<Match>comparingInt(m -> -m.score().overall())
                .thenComparing(m -> key(m.id().jobPostingId())))
        .limit(limit)
        .toList();
  }

  @Override
  public List<Match> findAboveThresholdByJob(JobPostingId job, int offset, int limit) {
    return findByJob(job).stream()
        .filter(m -> m.state() == MatchState.ABOVE_THRESHOLD)
        .sorted(
            Comparator.<Match>comparingInt(m -> -m.score().overall())
                .thenComparing(m -> key(m.id().jobSeekerId())))
        .skip(offset)
        .limit(limit)
        .toList();
  }

  @Override
  public Map<JobPostingId, Integer> findScores(JobSeekerId seeker, Collection<JobPostingId> jobs) {
    Map<JobPostingId, Integer> scores = new HashMap<>();
    for (JobPostingId job : jobs) {
      Match m = rows.get(new MatchId(seeker, job));
      if (m != null && m.state() != MatchState.WITHDRAWN) {
        scores.put(job, m.score().overall());
      }
    }
    return scores;
  }

  @Override
  public void saveAll(Collection<Match> matches) {
    if (matches.size() > 200) {
      throw new IllegalArgumentException("chunk of " + matches.size() + " > 200");
    }
    chunkSizes.add(matches.size());
    matches.forEach(m -> rows.put(m.id(), m));
    countSave();
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    int before = rows.size();
    rows.keySet().removeIf(k -> k.jobSeekerId().equals(seeker));
    return before - rows.size();
  }

  @Override
  public Object snapshot() {
    return List.of(super.snapshot(), new ArrayList<>(chunkSizes));
  }

  @Override
  @SuppressWarnings("unchecked") // made by snapshot()
  public void restore(Object snapshot) {
    List<Object> parts = (List<Object>) snapshot;
    super.restore(parts.get(0));
    chunkSizes = new ArrayList<>((List<Integer>) parts.get(1));
  }
}

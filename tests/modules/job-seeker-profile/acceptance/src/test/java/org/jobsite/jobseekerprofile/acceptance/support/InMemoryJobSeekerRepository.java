package org.jobsite.jobseekerprofile.acceptance.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.EmailAddress;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.MobileNumber;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/**
 * In-memory {@link JobSeekerRepository} (Foundations §10.3). Like the JPA adapter it keeps email
 * and mobile unique among stored seekers ({@code uq_job_seeker_email} / {@code _mobile}, partial
 * indexes: a {@code DELETED} seeker holds no contact and frees both, INV-BC04-15) and reports a
 * violation on {@link #add} as {@code _EMAIL_TAKEN} / {@code _MOBILE_TAKEN} (kind CONFLICT). {@link
 * #raceOnNextAdd} simulates a concurrent registration that commits between the uniqueness pre-check
 * and the insert (T-BC04-A04). Stored instances are the aggregates themselves (no rollback): tests
 * assert on results and events.
 */
public final class InMemoryJobSeekerRepository implements JobSeekerRepository {

  private final Map<JobSeekerId, JobSeeker> seekers = new LinkedHashMap<>();
  private String raceCode;

  /** The next {@link #add} fails with this code (EMAIL_TAKEN or MOBILE_TAKEN), once. */
  public void raceOnNextAdd(String code) {
    this.raceCode = Objects.requireNonNull(code, "code");
  }

  @Override
  public synchronized Optional<JobSeeker> findById(JobSeekerId id) {
    return Optional.ofNullable(seekers.get(id));
  }

  @Override
  public synchronized Result<Void> add(JobSeeker seeker) {
    Objects.requireNonNull(seeker, "seeker");
    if (raceCode != null) {
      String code = raceCode;
      raceCode = null;
      return Result.failure(Error.conflict(code, "unique violation (simulated race)"));
    }
    if (seekers.containsKey(seeker.id())) {
      throw new IllegalStateException("seeker " + seeker.id() + " already stored");
    }
    if (seeker.contact() != null) {
      if (existsByEmail(seeker.contact().email())) {
        return Result.failure(Error.conflict(Codes.EMAIL_TAKEN, "uq_job_seeker_email"));
      }
      if (existsByMobile(seeker.contact().mobile())) {
        return Result.failure(Error.conflict(Codes.MOBILE_TAKEN, "uq_job_seeker_mobile"));
      }
    }
    seekers.put(seeker.id(), seeker);
    return Result.success();
  }

  @Override
  public synchronized void save(JobSeeker seeker) {
    Objects.requireNonNull(seeker, "seeker");
    if (!seekers.containsKey(seeker.id())) {
      throw new IllegalStateException("save of unknown seeker " + seeker.id() + "; use add");
    }
    seekers.put(seeker.id(), seeker);
  }

  @Override
  public synchronized boolean existsByEmail(EmailAddress email) {
    return seekers.values().stream()
        .anyMatch(s -> s.contact() != null && s.contact().email().equals(email));
  }

  @Override
  public synchronized boolean existsByMobile(MobileNumber mobile) {
    return seekers.values().stream()
        .anyMatch(s -> s.contact() != null && s.contact().mobile().equals(mobile));
  }

  @Override
  public synchronized Optional<JobSeeker> findByPublicLinkToken(String token) {
    return seekers.values().stream()
        .filter(s -> s.publicProfileLink() != null && s.publicProfileLink().token().equals(token))
        .findFirst();
  }

  @Override
  public synchronized List<JobSeekerId> findIdsHoldingSkills(Set<SkillCode> codes) {
    return seekers.values().stream()
        .filter(s -> s.skillEntries().stream().anyMatch(e -> codes.contains(e.skillCode())))
        .map(JobSeeker::id)
        .toList();
  }

  @Override
  public synchronized List<JobSeeker> search(AccountStatus status, int page, int size) {
    List<JobSeeker> matching = new ArrayList<>();
    for (JobSeeker s : seekers.values()) {
      if (status == null || s.accountStatus() == status) {
        matching.add(s);
      }
    }
    int from = Math.min(page * size, matching.size());
    int to = Math.min(from + size, matching.size());
    return List.copyOf(matching.subList(from, to));
  }

  @Override
  public synchronized long count(AccountStatus status) {
    return seekers.values().stream()
        .filter(s -> status == null || s.accountStatus() == status)
        .count();
  }

  /** Test read-back: the stored aggregate. */
  public synchronized JobSeeker get(JobSeekerId id) {
    JobSeeker s = seekers.get(id);
    if (s == null) {
      throw new AssertionError("no seeker " + id);
    }
    return s;
  }

  public synchronized int size() {
    return seekers.size();
  }
}

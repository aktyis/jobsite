package org.jobsite.jobseekerprofile.application.command;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.EmailAddress;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.MobileNumber;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/** Stores seekers by reference and counts saves. */
public final class InMemorySeekers implements JobSeekerRepository {

  public final Map<JobSeekerId, JobSeeker> rows = new HashMap<>();
  public int saves;

  @Override
  public Optional<JobSeeker> findById(JobSeekerId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public Result<Void> add(JobSeeker seeker) {
    rows.put(seeker.id(), seeker);
    return Result.success();
  }

  @Override
  public void save(JobSeeker seeker) {
    saves++;
    rows.put(seeker.id(), seeker);
  }

  @Override
  public boolean existsByEmail(EmailAddress email) {
    return false;
  }

  @Override
  public boolean existsByMobile(MobileNumber mobile) {
    return false;
  }

  @Override
  public Optional<JobSeeker> findByPublicLinkToken(String token) {
    return Optional.empty();
  }

  @Override
  public List<JobSeekerId> findIdsHoldingSkills(Set<SkillCode> codes) {
    return List.of();
  }

  @Override
  public List<JobSeeker> search(AccountStatus status, int page, int size) {
    return List.copyOf(rows.values());
  }

  @Override
  public long count(AccountStatus status) {
    return rows.size();
  }
}

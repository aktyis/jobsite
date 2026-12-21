package org.jobsite.jobseekerprofile.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.EmailAddress;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.MobileNumber;

/** Job seekers (package §11). */
public interface JobSeekerRepository {

  Optional<JobSeeker> findById(JobSeekerId id);

  /**
   * Loads the seeker for a change and holds its row lock until the transaction ends, so concurrent
   * changes are serialised (I08). In-memory stores need no lock.
   */
  default Optional<JobSeeker> findByIdForUpdate(JobSeekerId id) {
    return findById(id);
  }

  /** Inserts a new seeker; a unique email/mobile clash is {@code Error.conflict(_TAKEN)}. */
  Result<Void> add(JobSeeker seeker);

  void save(JobSeeker seeker);

  boolean existsByEmail(EmailAddress email);

  boolean existsByMobile(MobileNumber mobile);

  Optional<JobSeeker> findByPublicLinkToken(String token);

  List<JobSeekerId> findIdsHoldingSkills(Set<SkillCode> codes);

  List<JobSeeker> search(AccountStatus status, int page, int size);

  long count(AccountStatus status);
}

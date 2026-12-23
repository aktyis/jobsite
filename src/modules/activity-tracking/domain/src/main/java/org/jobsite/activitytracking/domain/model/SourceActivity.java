package org.jobsite.activitytracking.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/**
 * The domain's view of one consumed integration event (slice plan rule 3): what the activity
 * mapping needs, without the other modules' types. Subscribers translate their event into one of
 * these; the envelope's id and time travel separately.
 */
public sealed interface SourceActivity {

  /** The event type name, for logs. */
  String eventType();

  /** The main id of the event (an account, seeker, employer, ...), for logs; never free text. */
  UUID principalId();

  record SeekerRegistered(JobSeekerId seeker) implements SourceActivity {
    @Override
    public String eventType() {
      return "JobSeekerRegistered";
    }

    @Override
    public UUID principalId() {
      return seeker.value();
    }
  }

  record OnboardingLevelCompleted(JobSeekerId seeker, int level) implements SourceActivity {
    @Override
    public String eventType() {
      return "OnboardingLevelCompleted";
    }

    @Override
    public UUID principalId() {
      return seeker.value();
    }
  }

  record SeekerReactivated(JobSeekerId seeker, boolean byAdmin) implements SourceActivity {
    @Override
    public String eventType() {
      return "JobSeekerReactivated";
    }

    @Override
    public UUID principalId() {
      return seeker.value();
    }
  }

  record EmployerRegistered(EmployerId employer) implements SourceActivity {
    @Override
    public String eventType() {
      return "EmployerRegistered";
    }

    @Override
    public UUID principalId() {
      return employer.value();
    }
  }

  /** {@code employer} is null for a partner job. */
  record JobPublished(JobPostingId job, EmployerId employer, boolean fromPartner)
      implements SourceActivity {
    @Override
    public String eventType() {
      return "JobPublished";
    }

    @Override
    public UUID principalId() {
      return job.value();
    }
  }

  /** Either {@code searcher} or {@code guestSessionId} may be null (anonymous traffic). */
  record JobSearched(
      JobSeekerId searcher, String guestSessionId, SearchFilter filter, int resultCount)
      implements SourceActivity {
    @Override
    public String eventType() {
      return "JobSearched";
    }

    @Override
    public UUID principalId() {
      return searcher == null ? null : searcher.value();
    }
  }

  record JobViewed(JobSeekerId viewer, String guestSessionId, JobPostingId job)
      implements SourceActivity {
    @Override
    public String eventType() {
      return "JobViewed";
    }

    @Override
    public UUID principalId() {
      return viewer == null ? null : viewer.value();
    }
  }

  record JobSaved(JobSeekerId seeker, JobPostingId job) implements SourceActivity {
    @Override
    public String eventType() {
      return "JobSaved";
    }

    @Override
    public UUID principalId() {
      return seeker.value();
    }
  }

  record SearchSaved(JobSeekerId seeker, UUID savedSearchId) implements SourceActivity {
    @Override
    public String eventType() {
      return "SearchSaved";
    }

    @Override
    public UUID principalId() {
      return seeker.value();
    }
  }

  record MatchGenerated(JobSeekerId seeker, JobPostingId job) implements SourceActivity {
    @Override
    public String eventType() {
      return "MatchGenerated";
    }

    @Override
    public UUID principalId() {
      return seeker.value();
    }
  }

  record ShortlistGenerated(EmployerId employer, JobPostingId job) implements SourceActivity {
    @Override
    public String eventType() {
      return "ShortlistGenerated";
    }

    @Override
    public UUID principalId() {
      return employer.value();
    }
  }

  record CandidateAddedToTalentPool(EmployerId employer, JobSeekerId seeker)
      implements SourceActivity {
    @Override
    public String eventType() {
      return "CandidateAddedToTalentPool";
    }

    @Override
    public UUID principalId() {
      return employer.value();
    }
  }

  /** {@code job} may be null. The recruiter who searched is deliberately not carried. */
  record CandidateSearchPerformed(
      EmployerId employer, JobPostingId job, List<String> skillCodes, int resultCount)
      implements SourceActivity {
    public CandidateSearchPerformed {
      skillCodes = skillCodes == null ? List.of() : List.copyOf(skillCodes);
    }

    @Override
    public String eventType() {
      return "CandidateSearchPerformed";
    }

    @Override
    public UUID principalId() {
      return employer.value();
    }
  }

  /** The organisation name is deliberately not carried (INV-BC10-04). */
  record PartnerOnboarded(PartnerId partner) implements SourceActivity {
    @Override
    public String eventType() {
      return "PartnerOnboarded";
    }

    @Override
    public UUID principalId() {
      return partner.value();
    }
  }

  record JobApplied(JobSeekerId seeker, JobPostingId job) implements SourceActivity {
    @Override
    public String eventType() {
      return "JobApplied";
    }

    @Override
    public UUID principalId() {
      return seeker.value();
    }
  }

  /** {@code seeker} is null for a purged application (CX-09). */
  record ApplicationStatusChanged(
      UUID applicationId,
      String newStatus,
      JobSeekerId seeker,
      JobPostingId job,
      EmployerId employer)
      implements SourceActivity {
    @Override
    public String eventType() {
      return "ApplicationStatusChanged";
    }

    @Override
    public UUID principalId() {
      return applicationId;
    }
  }

  record CandidateHired(JobSeekerId seeker, JobPostingId job) implements SourceActivity {
    @Override
    public String eventType() {
      return "CandidateHired";
    }

    @Override
    public UUID principalId() {
      return seeker.value();
    }
  }

  /** {@code actorType} is the type found for the account's activation, or null if none. */
  record AccountLocked(UUID userAccountId, ActivityActorType actorType) implements SourceActivity {
    public AccountLocked {
      Objects.requireNonNull(userAccountId, "userAccountId");
    }

    @Override
    public String eventType() {
      return "AccountLocked";
    }

    @Override
    public UUID principalId() {
      return userAccountId;
    }

    /** The same event with the actor type looked up. */
    public AccountLocked withActorType(ActivityActorType type) {
      return new AccountLocked(userAccountId, type);
    }
  }

  record UserAccountActivated(UUID userAccountId, AccountKind kind) implements SourceActivity {
    @Override
    public String eventType() {
      return "UserAccountActivated";
    }

    @Override
    public UUID principalId() {
      return userAccountId;
    }
  }
}

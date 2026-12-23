package org.jobsite.matching.application;

import java.time.Clock;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.matching.application.command.BehaviorSignalInboxPurger;
import org.jobsite.matching.domain.port.EmployerMembershipPort;
import org.jobsite.matching.domain.port.MatchingProfileSource;
import org.jobsite.matching.domain.port.SeekerLock;
import org.jobsite.matching.domain.port.TaxonomyCodeChecker;
import org.jobsite.matching.domain.repository.BehaviorProfileRepository;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;
import org.jobsite.matching.domain.repository.JobQualificationRequirementRepository;
import org.jobsite.matching.domain.repository.MatchOutcomeRepository;
import org.jobsite.matching.domain.repository.MatchRepository;
import org.jobsite.matching.domain.repository.MatchingPolicyRepository;
import org.jobsite.matching.domain.repository.PurgedSeekerRepository;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;
import org.jobsite.matching.domain.repository.RecommendationRepository;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.jobsite.matching.domain.repository.ShortlistRepository;
import org.jobsite.matching.domain.repository.TalentPoolRepository;
import org.jobsite.matching.domain.repository.WeeklyBatchRunRepository;
import org.jobsite.matching.domain.service.MatchScoringService;

/** Everything the BC-11 application layer needs from outside (seam TS-1, exact order). */
public record MatchingDependencies(
    MatchingPolicyRepository policies,
    MatchRepository matches,
    ShortlistRepository shortlists,
    TalentPoolRepository talentPools,
    JobQualificationRequirementRepository qualificationRequirements,
    RecommendationRepository recommendations,
    SeekerMatchingViewRepository seekerViews,
    JobMatchingViewRepository jobViews,
    BehaviorProfileRepository behaviorProfiles,
    MatchOutcomeRepository outcomes,
    RecalculationTaskRepository tasks,
    PurgedSeekerRepository purgedSeekers,
    WeeklyBatchRunRepository weeklyRuns,
    MatchingProfileSource profileSource,
    EmployerMembershipPort memberships,
    TaxonomyCodeChecker taxonomy,
    SeekerLock seekerLock,
    BehaviorSignalInboxPurger inboxPurger,
    MatchScoringService scoring,
    MatchingSettings settings,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {}

package org.jobsite.matching.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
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

/** What the command handlers share (plain values, not the settings record). */
public record CommandDependencies(
    MatchingPolicyRepository policies,
    MatchRepository matches,
    ShortlistRepository shortlists,
    TalentPoolRepository talentPools,
    JobQualificationRequirementRepository qualifications,
    RecommendationRepository recommendations,
    SeekerMatchingViewRepository seekerViews,
    JobMatchingViewRepository jobViews,
    BehaviorProfileRepository behavior,
    MatchOutcomeRepository outcomes,
    RecalculationTaskRepository tasks,
    PurgedSeekerRepository purged,
    WeeklyBatchRunRepository weeklyRuns,
    MatchingProfileSource profileSource,
    EmployerMembershipPort memberships,
    TaxonomyCodeChecker taxonomy,
    SeekerLock seekerLock,
    BehaviorSignalInboxPurger inboxPurger,
    MatchScoringService scoring,
    int chunkSize,
    boolean defaultVisible,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {}

package org.jobsite.matching.application.query;

import org.jobsite.matching.domain.port.EmployerMembershipPort;
import org.jobsite.matching.domain.repository.BehaviorProfileRepository;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;
import org.jobsite.matching.domain.repository.JobQualificationRequirementRepository;
import org.jobsite.matching.domain.repository.MatchRepository;
import org.jobsite.matching.domain.repository.MatchingPolicyRepository;
import org.jobsite.matching.domain.repository.RecommendationRepository;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.jobsite.matching.domain.repository.ShortlistRepository;
import org.jobsite.matching.domain.repository.TalentPoolRepository;

/** What the query handlers read (plain values; no settings record). */
public record QueryDependencies(
    MatchingPolicyRepository policies,
    MatchRepository matches,
    ShortlistRepository shortlists,
    TalentPoolRepository talentPools,
    JobQualificationRequirementRepository qualifications,
    RecommendationRepository recommendations,
    SeekerMatchingViewRepository seekerViews,
    JobMatchingViewRepository jobViews,
    BehaviorProfileRepository behavior,
    EmployerMembershipPort memberships) {}

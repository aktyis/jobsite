package org.jobsite.matching.application.command;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.matching.application.query.CandidateCardView;
import org.jobsite.matching.application.query.CandidateCards;
import org.jobsite.matching.contracts.events.CandidateSearchPerformed;
import org.jobsite.matching.domain.model.CandidateSearchCriteria;
import org.jobsite.matching.domain.model.CandidateSearchResult;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.port.EmployerMembership;
import org.jobsite.matching.domain.service.CandidateSearch;

/** Candidate search; every accepted search publishes exactly one #52 (INV-BC11-34). */
public final class SearchCandidatesHandler
    implements CommandHandler<SearchCandidates, Page<CandidateCardView>> {

  private static final int POOL_PAGE = 500;

  private final CommandDependencies d;
  private final EmployerAccess access;
  private final CandidateSearch search = new CandidateSearch();

  public SearchCandidatesHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new EmployerAccess(d.memberships(), d.jobViews());
  }

  @Override
  public Class<SearchCandidates> commandType() {
    return SearchCandidates.class;
  }

  @Override
  public Result<Page<CandidateCardView>> handle(SearchCandidates c) {
    Result<EmployerMembership> member = access.member(c.actor());
    if (!member.isSuccess()) {
      return Result.failure(member.error());
    }
    if (c.forJob() != null) {
      Result<JobMatchingView> job = access.ownedJob(member.value(), c.forJob(), false);
      if (!job.isSuccess()) {
        return Result.failure(job.error());
      }
    }
    Result<CandidateSearchCriteria> criteria = criteria(c);
    if (!criteria.isSuccess()) {
      return Result.failure(criteria.error());
    }
    List<SeekerMatchingView> pool = new ArrayList<>();
    JobSeekerId after = null;
    while (true) {
      List<SeekerMatchingView> page = d.seekerViews().findActiveWithProfile(after, POOL_PAGE);
      pool.addAll(page);
      if (page.size() < POOL_PAGE) {
        break;
      }
      after = page.get(page.size() - 1).jobSeekerId();
    }
    Map<JobSeekerId, Match> matches = new HashMap<>();
    if (c.forJob() != null) {
      for (Match m : d.matches().findByJob(c.forJob())) {
        matches.put(m.id().jobSeekerId(), m);
      }
    }
    CandidateSearchResult result =
        search.search(criteria.value(), pool, matches, c.page(), c.size());
    Map<JobSeekerId, SeekerMatchingView> byId = new HashMap<>();
    pool.forEach(v -> byId.put(v.jobSeekerId(), v));
    List<CandidateCardView> cards =
        result.hits().stream()
            .map(h ->
                CandidateCards.of(
                    byId.get(h.id()), h.matchPercentage() == null ? null : matches.get(h.id())))
            .toList();
    d.events()
        .publish(
            new CandidateSearchPerformed(
                member.value().employerId(),
                c.actor().userAccountId(),
                c.forJob(),
                criteria.value().skills().stream().map(SkillCode::value).sorted().toList(),
                (int) Math.min(result.totalHits(), Integer.MAX_VALUE)));
    return Result.success(new Page<>(cards, c.page(), c.size(), result.totalHits()));
  }

  private Result<CandidateSearchCriteria> criteria(SearchCandidates c) {
    if (c.availability() != null) {
      return Result.failure(MatchingErrors.availabilityNotSupported());
    }
    Set<SkillCode> skills = new HashSet<>();
    for (String code : orEmpty(c.skillCodes())) {
      Result<SkillCode> parsed = SkillCode.of(code);
      if (!parsed.isSuccess()) {
        return Result.failure(MatchingErrors.invalidSearchCriteria("invalid skill code"));
      }
      skills.add(parsed.value());
    }
    Set<TrainingProgramCode> programs = new HashSet<>();
    for (String code : orEmpty(c.trainingProgramCodes())) {
      try {
        programs.add(new TrainingProgramCode(code));
      } catch (IllegalArgumentException e) {
        return Result.failure(
            MatchingErrors.invalidSearchCriteria("invalid training program code"));
      }
    }
    EducationLevel education = null;
    if (c.minEducationLevelCode() != null) {
      Result<Optional<EducationLevel>> level =
          d.taxonomy().educationLevel(c.minEducationLevelCode());
      if (!level.isSuccess()) {
        return Result.failure(level.error());
      }
      if (level.value().isEmpty()) {
        return Result.failure(MatchingErrors.invalidSearchCriteria("unknown education level code"));
      }
      education = level.value().get();
    }
    return CandidateSearchCriteria.validated(
        new CandidateSearchCriteria(
            skills,
            education,
            programs,
            c.minYearsExperience(),
            new HashSet<>(orEmpty(c.governorateCodes())),
            c.availability(),
            c.forJob()));
  }

  private static Set<String> orEmpty(Set<String> codes) {
    return codes == null ? Set.of() : codes;
  }
}

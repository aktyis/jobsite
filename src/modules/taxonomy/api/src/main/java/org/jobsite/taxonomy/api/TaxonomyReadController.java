package org.jobsite.taxonomy.api;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.application.query.GetOccupation;
import org.jobsite.taxonomy.application.query.GetReferenceList;
import org.jobsite.taxonomy.application.query.GetRelease;
import org.jobsite.taxonomy.application.query.GetSkill;
import org.jobsite.taxonomy.application.query.GetTrainingProgram;
import org.jobsite.taxonomy.application.query.ListReleases;
import org.jobsite.taxonomy.application.query.SearchOccupations;
import org.jobsite.taxonomy.application.query.SearchSkills;
import org.jobsite.taxonomy.application.query.SearchTrainingPrograms;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** BC-02 read endpoints, open to every role incl. GUEST (§12; AC-BC02-10). */
@RestController
@RequestMapping("/api/v1/")
public class TaxonomyReadController {

  private final QueryBus queries;

  public TaxonomyReadController(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @GetMapping("/skills")
  @PublicEndpoint
  public ResponseEntity<?> searchSkills(
      @RequestParam(name = "q", required = false) String q,
      @RequestParam(name = "lang", defaultValue = "en") String lang,
      @RequestParam(name = "type", required = false) String type,
      @RequestParam(name = "includeRetired", defaultValue = "false") boolean includeRetired,
      @RequestParam(name = "limit", defaultValue = "20") int limit) {
    SkillType skillType = null;
    if (type != null && !type.isBlank()) {
      try {
        skillType = SkillType.valueOf(type.strip().toUpperCase(java.util.Locale.ROOT));
      } catch (IllegalArgumentException e) {
        return ResultResponses.ok(Result.failure(TaxonomyErrors.invalidQuery()), x -> x);
      }
    }
    Language language = language(lang);
    SkillType filter = skillType;
    return ResultResponses.ok(
        queries.ask(new SearchSkills(q, language, limit, includeRetired, filter)),
        ApiMapper::skills);
  }

  @GetMapping("/skills/{code}")
  @PublicEndpoint
  public ResponseEntity<?> skill(@PathVariable("code") String code) {
    return ResultResponses.ok(queries.ask(new GetSkill(code)), ApiMapper::skill);
  }

  @GetMapping("/occupations")
  @PublicEndpoint
  public ResponseEntity<?> searchOccupations(
      @RequestParam(name = "q", required = false) String q,
      @RequestParam(name = "lang", defaultValue = "en") String lang,
      @RequestParam(name = "parent", required = false) String parent,
      @RequestParam(name = "includeRetired", defaultValue = "false") boolean includeRetired,
      @RequestParam(name = "limit", defaultValue = "20") int limit) {
    OccupationCode parentCode = null;
    if (parent != null && !parent.isBlank()) {
      var parsed = OccupationCode.of(parent);
      if (parsed.isFailure()) {
        return ResultResponses.ok(Result.failure(TaxonomyErrors.invalidQuery()), x -> x);
      }
      parentCode = parsed.value();
    }
    return ResultResponses.ok(
        queries.ask(new SearchOccupations(q, language(lang), limit, includeRetired, parentCode)),
        ApiMapper::occupations);
  }

  @GetMapping("/occupations/{code}")
  @PublicEndpoint
  public ResponseEntity<?> occupation(@PathVariable("code") String code) {
    return ResultResponses.ok(queries.ask(new GetOccupation(code)), ApiMapper::occupation);
  }

  @GetMapping("/training-programs")
  @PublicEndpoint
  public ResponseEntity<?> searchTrainingPrograms(
      @RequestParam(name = "q", required = false) String q,
      @RequestParam(name = "lang", defaultValue = "en") String lang,
      @RequestParam(name = "includeRetired", defaultValue = "false") boolean includeRetired,
      @RequestParam(name = "limit", defaultValue = "20") int limit) {
    return ResultResponses.ok(
        queries.ask(new SearchTrainingPrograms(q, language(lang), limit, includeRetired)),
        ApiMapper::trainingPrograms);
  }

  @GetMapping("/training-programs/{code}")
  @PublicEndpoint
  public ResponseEntity<?> trainingProgram(@PathVariable("code") String code) {
    return ResultResponses.ok(
        queries.ask(new GetTrainingProgram(code)), ApiMapper::trainingProgram);
  }

  @GetMapping("/reference-lists/{listKey}")
  @PublicEndpoint
  public ResponseEntity<?> referenceList(
      @PathVariable("listKey") String listKey,
      @RequestParam(name = "includeRetired", defaultValue = "false") boolean includeRetired) {
    Optional<ReferenceListKey> key = listKey(listKey);
    if (key.isEmpty()) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.referenceListNotFound()), x -> x);
    }
    return ResultResponses.ok(
        queries.ask(new GetReferenceList(key.get(), includeRetired)), ApiMapper::referenceList);
  }

  @GetMapping("/taxonomy-releases")
  @PublicEndpoint
  public ResponseEntity<?> releases(
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size) {
    return ResultResponses.ok(queries.ask(new ListReleases(page, size)), ApiMapper::releases);
  }

  @GetMapping("/taxonomy-releases/current")
  @PublicEndpoint
  public ResponseEntity<?> currentRelease() {
    return ResultResponses.ok(queries.ask(new GetRelease(null)), ApiMapper::release);
  }

  @GetMapping("/taxonomy-releases/{version}")
  @PublicEndpoint
  public ResponseEntity<?> release(@PathVariable("version") long version) {
    if (version < 1) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.releaseNotFound()), x -> x);
    }
    return ResultResponses.ok(
        queries.ask(new GetRelease(new TaxonomyVersion(version))), ApiMapper::release);
  }

  /** {@code lang} through the kernel parser (case-insensitive, N-5); unknown → no language. */
  static Language language(String lang) {
    Result<Language> parsed = Language.of(lang);
    return parsed.isSuccess() ? parsed.value() : null;
  }

  static Optional<ReferenceListKey> listKey(String name) {
    for (ReferenceListKey k : ReferenceListKey.values()) {
      if (k.name().equals(name)) {
        return Optional.of(k);
      }
    }
    return Optional.empty();
  }
}

package org.jobsite.jobseekerprofile.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobseekerprofile.api.dto.AccountDeletionStatusResponse;
import org.jobsite.jobseekerprofile.api.dto.BehaviorConsentRequest;
import org.jobsite.jobseekerprofile.api.dto.BehaviorConsentResponse;
import org.jobsite.jobseekerprofile.api.dto.DeactivationRequest;
import org.jobsite.jobseekerprofile.api.dto.DeletionRequest;
import org.jobsite.jobseekerprofile.api.dto.JobPreferenceRequest;
import org.jobsite.jobseekerprofile.api.dto.OnboardingStatusResponse;
import org.jobsite.jobseekerprofile.api.dto.PublicLinkRequest;
import org.jobsite.jobseekerprofile.api.dto.PublicLinkResponse;
import org.jobsite.jobseekerprofile.api.dto.VisibilityRequest;
import org.jobsite.jobseekerprofile.api.dto.VisibilityResponse;
import org.jobsite.jobseekerprofile.application.command.ChangeBehaviorConsentCommand;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityCommand;
import org.jobsite.jobseekerprofile.application.command.CompleteOnboardingLevelCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.DisablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.DismissNudgesCommand;
import org.jobsite.jobseekerprofile.application.command.EditProfileSectionCommand;
import org.jobsite.jobseekerprofile.application.command.EnablePublicProfileLinkCommand;
import org.jobsite.jobseekerprofile.application.command.PublicProfileLinkDto;
import org.jobsite.jobseekerprofile.application.command.ReactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.RequestAccountDeletionCommand;
import org.jobsite.jobseekerprofile.application.command.SetJobPreferencesCommand;
import org.jobsite.jobseekerprofile.application.query.AccountDeletionStatusDto;
import org.jobsite.jobseekerprofile.application.query.ExportMyDataQuery;
import org.jobsite.jobseekerprofile.application.query.GetAccountDeletionStatusQuery;
import org.jobsite.jobseekerprofile.application.query.GetMyProfileQuery;
import org.jobsite.jobseekerprofile.application.query.GetProfileCompletenessQuery;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.application.query.ProfileCompletenessDto;
import org.jobsite.jobseekerprofile.application.query.SeekerDataExport;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.jobseekerprofile.domain.model.SalaryRange;
import org.jobsite.jobseekerprofile.domain.model.SectionData;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code /job-seekers/me/**}: profile, onboarding, privacy and lifecycle (package §12). */
@RestController
@RequestMapping("/api/v1/job-seekers/me")
public class SeekerProfileController {

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;
  private final ObjectMapper json;

  public SeekerProfileController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser, ObjectMapper json) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
    this.json = Objects.requireNonNull(json, "json");
  }

  private JobSeekerId me() {
    return Outcomes.me(currentUser);
  }

  private MyProfileDto profile(JobSeekerId id) {
    return Outcomes.value(queries.ask(new GetMyProfileQuery(id)));
  }

  // ---------------------------------------------------------------- profile

  @GetMapping
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public JsonNode myProfile(Locale locale) {
    return Outcomes.myProfile(json, profile(me()), locale);
  }

  @PutMapping("/sections/{section}")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public JsonNode editSection(
      @PathVariable String section, @RequestBody JsonNode body, Locale locale) {
    ProfileSection s = RegistrationController.parse(ProfileSection.class, section);
    if (s == null) {
      throw Outcomes.problem(
          HttpStatus.NOT_FOUND,
          Error.notFound("COMMON_NOT_FOUND", "Unknown profile section."),
          Map.of());
    }
    SectionData data;
    try {
      data = json.treeToValue(body, sectionType(s));
    } catch (Exception e) {
      throw Outcomes.problem(
          HttpStatus.BAD_REQUEST, JobSeekerProfileErrors.fieldInvalid(), Map.of());
    }
    JobSeekerId id = me();
    Outcomes.value(commands.send(new EditProfileSectionCommand(id, s, data)));
    return Outcomes.myProfile(json, profile(id), locale);
  }

  static Class<? extends SectionData> sectionType(ProfileSection s) {
    return switch (s) {
      case PERSONAL -> SectionData.Personal.class;
      case EDUCATION -> SectionData.Education.class;
      case EXPERIENCE -> SectionData.Experience.class;
      case SKILLS -> SectionData.Skills.class;
      case TRAINING -> SectionData.Training.class;
      case RECENT_SALARY -> SectionData.RecentSalary.class;
      case ADDRESSES -> SectionData.Addresses.class;
      case SOCIAL_AND_BIO -> SectionData.SocialAndBio.class;
    };
  }

  @GetMapping("/completeness")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ProfileCompletenessDto completeness() {
    return Outcomes.value(queries.ask(new GetProfileCompletenessQuery(me())));
  }

  @PostMapping("/nudges/dismissal")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ResponseEntity<Void> dismissNudges() {
    Outcomes.value(commands.send(new DismissNudgesCommand(me())));
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/onboarding-levels/{level}/completion")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public OnboardingStatusResponse completeLevel(@PathVariable int level) {
    OnboardingLevel l = OnboardingLevel.ofNumber(level);
    if (l == null) {
      throw Outcomes.problem(
          HttpStatus.BAD_REQUEST, JobSeekerProfileErrors.fieldInvalid(), Map.of());
    }
    JobSeekerId id = me();
    Result<Void> r = commands.send(new CompleteOnboardingLevelCommand(id, l));
    if (r.isFailure() && r.error().code().equals(JobSeekerProfileErrors.LEVEL2_INCOMPLETE)) {
      throw Outcomes.problem(
          HttpStatus.UNPROCESSABLE_ENTITY, r.error(), Map.of("missing", missing(profile(id))));
    }
    Outcomes.value(r);
    MyProfileDto p = profile(id);
    return new OnboardingStatusResponse(p.onboardingLevel().number(), p.eligibleForMatching());
  }

  /** The Level 2 sections still empty (INV-BC04-02). */
  static List<String> missing(MyProfileDto p) {
    List<String> out = new java.util.ArrayList<>();
    if (p.education().isEmpty()) {
      out.add(ProfileSection.EDUCATION.name());
    }
    if (p.skills().isEmpty()) {
      out.add(ProfileSection.SKILLS.name());
    }
    if (p.currentAddress() == null) {
      out.add(ProfileSection.ADDRESSES.name());
    }
    return out;
  }

  @PutMapping("/preferences")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public JobPreferenceRequest setPreferences(@RequestBody JobPreferenceRequest body) {
    JobPreference preferences;
    try {
      preferences = preferences(body);
    } catch (IllegalArgumentException e) {
      throw Outcomes.problem(
          HttpStatus.BAD_REQUEST, JobSeekerProfileErrors.fieldInvalid(), Map.of());
    }
    Outcomes.value(commands.send(new SetJobPreferencesCommand(me(), preferences)));
    return body;
  }

  static JobPreference preferences(JobPreferenceRequest b) {
    Set<Location> locations = new LinkedHashSet<>();
    if (b.locations() != null) {
      b.locations().forEach(l -> locations.add(new Location(l.governorate(), l.locality())));
    }
    var s = b.salaryRange();
    return new JobPreference(
        enums(b.jobTypes(), ContractType::valueOf),
        b.industryCodes() == null ? Set.of() : new LinkedHashSet<>(b.industryCodes()),
        locations,
        s == null
            ? null
            : new SalaryRange(
                s.min(),
                s.max(),
                s.currency() == null ? null : java.util.Currency.getInstance(s.currency())),
        enums(b.workArrangements(), WorkArrangement::valueOf));
  }

  private static <E> Set<E> enums(List<String> values, Function<String, E> parse) {
    Set<E> out = new LinkedHashSet<>();
    if (values != null) {
      values.forEach(v -> out.add(parse.apply(v)));
    }
    return out;
  }

  // ---------------------------------------------------------------- privacy

  @PutMapping("/visibility")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public VisibilityResponse visibility(@RequestBody VisibilityRequest body) {
    ProfileVisibility v = RegistrationController.parse(ProfileVisibility.class, body.visibility());
    if (v == null) {
      throw Outcomes.problem(
          HttpStatus.BAD_REQUEST, JobSeekerProfileErrors.fieldInvalid(), Map.of());
    }
    JobSeekerId id = me();
    Outcomes.value(commands.send(new ChangeProfileVisibilityCommand(id, v)));
    MyProfileDto p = profile(id);
    return new VisibilityResponse(p.visibility().name(), p.publicLinkActive());
  }

  @PutMapping("/public-link")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public PublicLinkResponse publicLink(@RequestBody PublicLinkRequest body) {
    JobSeekerId id = me();
    if (!body.enabled()) {
      Outcomes.value(commands.send(new DisablePublicProfileLinkCommand(id)));
      return new PublicLinkResponse(false, null, null, List.of());
    }
    Set<PublicField> fields = null;
    if (body.publicFields() != null) {
      fields = new LinkedHashSet<>();
      for (String f : body.publicFields()) {
        PublicField field = RegistrationController.parse(PublicField.class, f);
        if (field == null) {
          throw Outcomes.problem(
              HttpStatus.BAD_REQUEST, JobSeekerProfileErrors.fieldInvalid(), Map.of());
        }
        fields.add(field);
      }
    }
    PublicProfileLinkDto link =
        Outcomes.value(commands.send(new EnablePublicProfileLinkCommand(id, fields)));
    return new PublicLinkResponse(
        true,
        link.url().toString(),
        link.qrPayload(),
        profile(id).publicFields().stream().map(Enum::name).sorted().toList());
  }

  @PutMapping("/behavior-consent")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public BehaviorConsentResponse behaviorConsent(@RequestBody BehaviorConsentRequest body) {
    JobSeekerId id = me();
    Outcomes.value(commands.send(new ChangeBehaviorConsentCommand(id, body.consentGiven())));
    MyProfileDto p = profile(id);
    return new BehaviorConsentResponse(p.behaviorConsentGiven(), p.behaviorConsentChangedAt());
  }

  // ---------------------------------------------------------------- lifecycle

  @PostMapping("/deactivation")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ResponseEntity<Void> deactivate(@RequestBody DeactivationRequest body) {
    Outcomes.value(
        commands.send(
            new DeactivateJobSeekerCommand(me(), body.reason(), false, body.confirmed())));
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/reactivation")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ResponseEntity<Void> reactivate() {
    Outcomes.value(commands.send(new ReactivateJobSeekerCommand(me(), false)));
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/deletion-request")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ResponseEntity<AccountDeletionStatusResponse> requestDeletion(
      @RequestBody DeletionRequest body) {
    Outcomes.value(commands.send(new RequestAccountDeletionCommand(me(), body.confirmed())));
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .body(new AccountDeletionStatusResponse("REQUESTED", List.of(), null, null));
  }

  @GetMapping("/deletion-request")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public AccountDeletionStatusResponse deletionStatus() {
    AccountDeletionStatusDto d =
        Outcomes.value(queries.ask(new GetAccountDeletionStatusQuery(me())));
    return new AccountDeletionStatusResponse(
        d.state().name(),
        d.acknowledgedContexts().stream().map(Enum::name).sorted().toList(),
        d.requestedAt(),
        d.completedAt());
  }

  @GetMapping("/data-export")
  @PreAuthorize("hasRole('JOB_SEEKER')")
  public ResponseEntity<SeekerDataExport> dataExport() {
    SeekerDataExport export = Outcomes.value(queries.ask(new ExportMyDataQuery(me())));
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.setContentDisposition(
        ContentDisposition.attachment().filename("jobsite-data-export.json").build());
    return new ResponseEntity<>(export, headers, HttpStatus.OK);
  }
}

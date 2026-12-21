package org.jobsite.jobseekerprofile.api;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobseekerprofile.api.dto.FieldErrorResponse;
import org.jobsite.jobseekerprofile.api.dto.RegisterJobSeekerRequest;
import org.jobsite.jobseekerprofile.api.dto.RegisteredJobSeekerResponse;
import org.jobsite.jobseekerprofile.application.command.RegisterJobSeekerCommand;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code POST /job-seekers}: guest registration (US-01, package §12). */
@RestController
@RequestMapping("/api/v1/job-seekers")
public class RegistrationController {

  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  private static final Pattern MOBILE = Pattern.compile("^\\+97[02]5[69]\\d{7}$");

  private final CommandBus commands;
  private final String loginUrl;
  private final String recoveryUrl;

  public RegistrationController(
      CommandBus commands,
      @Value("${jobsite.jobseeker.registration.login-url:/login}") String loginUrl,
      @Value("${jobsite.jobseeker.registration.recovery-url:/account-recovery}")
          String recoveryUrl) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.loginUrl = loginUrl;
    this.recoveryUrl = recoveryUrl;
  }

  @PostMapping
  @PublicEndpoint
  public ResponseEntity<RegisteredJobSeekerResponse> register(
      @RequestBody RegisterJobSeekerRequest body, Locale locale) {
    List<FieldErrorResponse> errors = new ArrayList<>();
    Gender gender = parse(Gender.class, body.gender());
    Language language =
        body.preferredLanguage() == null
            ? Language.AR
            : parse(Language.class, body.preferredLanguage());
    check(
        errors, "firstName", blank(body.firstName()), JobSeekerProfileErrors.INVALID_NAME, locale);
    check(errors, "lastName", blank(body.lastName()), JobSeekerProfileErrors.INVALID_NAME, locale);
    check(
        errors,
        "email",
        body.email() == null || !EMAIL.matcher(body.email().strip()).matches(),
        JobSeekerProfileErrors.INVALID_EMAIL,
        locale);
    check(
        errors,
        "mobile",
        body.mobile() == null || !MOBILE.matcher(body.mobile().strip()).matches(),
        JobSeekerProfileErrors.INVALID_MOBILE,
        locale);
    check(
        errors, "password", blank(body.password()), JobSeekerProfileErrors.PASSWORD_POLICY, locale);
    check(errors, "gender", gender == null, JobSeekerProfileErrors.FIELD_INVALID, locale);
    check(
        errors,
        "preferredLanguage",
        language == null,
        JobSeekerProfileErrors.FIELD_INVALID,
        locale);
    if (!errors.isEmpty()) {
      throw Outcomes.problem(
          HttpStatus.BAD_REQUEST,
          Error.validation(CommonCodes.VALIDATION_FAILED, "The request has invalid fields."),
          Map.of("errors", errors));
    }
    Result<JobSeekerId> result =
        commands.send(
            new RegisterJobSeekerCommand(
                body.firstName(),
                body.lastName(),
                body.email(),
                body.mobile(),
                body.password().toCharArray(),
                gender,
                language));
    JobSeekerId id =
        Outcomes.value(
            result,
            e ->
                e.code().equals(JobSeekerProfileErrors.EMAIL_TAKEN)
                        || e.code().equals(JobSeekerProfileErrors.MOBILE_TAKEN)
                    ? Map.of("loginUrl", loginUrl, "recoveryUrl", recoveryUrl)
                    : Map.of());
    return ResponseEntity.created(URI.create("/api/v1/job-seekers/" + id.value()))
        .body(new RegisteredJobSeekerResponse(id.value(), AccountStatus.PENDING_ACTIVATION.name()));
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  private static void check(
      List<FieldErrorResponse> errors, String field, boolean invalid, String code, Locale locale) {
    if (invalid) {
      errors.add(new FieldErrorResponse(field, code, ApiMessages.text(code, code, locale)));
    }
  }

  static <E extends Enum<E>> E parse(Class<E> type, String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return Enum.valueOf(type, value.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}

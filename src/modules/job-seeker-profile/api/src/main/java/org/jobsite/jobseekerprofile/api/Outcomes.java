package org.jobsite.jobseekerprofile.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.web.ProblemFactory;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.springframework.http.HttpStatus;

/** Shared controller helpers: the caller's seeker id, failures as problems, profile JSON. */
final class Outcomes {

  private Outcomes() {}

  /** {@code me}: the jobSeekerId of the authenticated JOB_SEEKER (package §12). */
  static JobSeekerId me(CurrentUser currentUser) {
    Actor actor = currentUser.actor();
    return new JobSeekerId(actor.userAccountId().value());
  }

  static <T> T value(Result<T> result) {
    return value(result, e -> Map.of());
  }

  /** The success value, or a problem with the extensions computed for the error. */
  static <T> T value(Result<T> result, Function<Error, Map<String, Object>> extensions) {
    if (result.isSuccess()) {
      return result.value();
    }
    Error e = result.error();
    throw new JobSeekerProblemException(ProblemFactory.statusOf(e.kind()), e, extensions.apply(e));
  }

  static JobSeekerProblemException problem(
      HttpStatus status, Error error, Map<String, Object> extensions) {
    return new JobSeekerProblemException(status, error, extensions);
  }

  /**
   * {@code MyProfileResponse}: the profile with {@code gender} as {@code {code,label}} in the
   * caller's language, module ids as plain values and null members left out.
   */
  static JsonNode myProfile(ObjectMapper json, MyProfileDto dto, Locale locale) {
    ObjectNode root = json.valueToTree(dto);
    if (dto.gender() != null) {
      ObjectNode gender = root.putObject("gender");
      gender.put("code", dto.gender().name());
      gender.put(
          "label", ApiMessages.text("gender." + dto.gender().name(), dto.gender().name(), locale));
    }
    if (dto.currentResume() != null) {
      ((ObjectNode) root.path("currentResume"))
          .put("resumeId", dto.currentResume().resumeId().value().toString());
    }
    return stripNulls(root);
  }

  /** Removes null members, recursively (absent = not shown). */
  static JsonNode stripNulls(JsonNode node) {
    if (node.isObject()) {
      List<String> remove = new ArrayList<>();
      for (Map.Entry<String, JsonNode> f : node.properties()) {
        if (f.getValue().isNull()) {
          remove.add(f.getKey());
        } else {
          stripNulls(f.getValue());
        }
      }
      ((ObjectNode) node).remove(remove);
    } else if (node.isArray()) {
      node.forEach(Outcomes::stripNulls);
    }
    return node;
  }
}

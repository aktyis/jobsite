package org.jobsite.applicationtracking.infrastructure.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.applicationtracking.domain.port.SeekerProfileSnapshotPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.EducationDto;
import org.jobsite.jobseekerprofile.contracts.api.ExperienceDto;
import org.jobsite.jobseekerprofile.contracts.api.LocationDto;
import org.jobsite.jobseekerprofile.contracts.api.PreferencesDto;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;
import org.jobsite.jobseekerprofile.contracts.api.SkillDto;
import org.jobsite.jobseekerprofile.contracts.api.TrainingDto;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-04 {@code SeekerProfileReader} as the {@link SeekerProfileSnapshotPort}. The snapshot body is
 * written by hand as versioned JSON ({@code "schema": 1}) with the six sections of the confirmed
 * profile: never reflected Jackson of a provider DTO, so a new provider field cannot leak into the
 * employer view. The DTO holds no name, contact or gender (INV-BC13-14); no key of the body is
 * called {@code name}, {@code email}, {@code mobile}, {@code phone} or {@code gender}. The upstream
 * bean is resolved at call time.
 */
public final class SeekerProfileSnapshotPortAdapter implements SeekerProfileSnapshotPort {

  private static final System.Logger LOG =
      System.getLogger(SeekerProfileSnapshotPortAdapter.class.getName());

  static final int SCHEMA_VERSION = 1;

  private final ObjectProvider<SeekerProfileReader> upstream;
  private final ObjectMapper mapper;

  public SeekerProfileSnapshotPortAdapter(
      ObjectProvider<SeekerProfileReader> upstream, ObjectMapper mapper) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
    this.mapper = Objects.requireNonNull(mapper, "mapper");
  }

  @Override
  public Result<SeekerProfileSnapshot> snapshot(JobSeekerId id) {
    Optional<ConfirmedSeekerProfile> found;
    try {
      found = upstream.getObject().findConfirmedProfile(id);
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "seeker profile module failed: jobSeekerId="
              + id.value()
              + " error="
              + e.getClass().getSimpleName());
      return Result.failure(ApplicationTrackingErrors.upstreamUnavailable());
    }
    if (found.isEmpty()) {
      return Result.failure(ApplicationTrackingErrors.profileNotFound());
    }
    ConfirmedSeekerProfile p = found.get();
    return Result.success(
        new SeekerProfileSnapshot(
            p.accountStatus(),
            body(p).toString(),
            p.profileRevision(),
            p.currentResumeDocumentId()));
  }

  ObjectNode body(ConfirmedSeekerProfile p) {
    ObjectNode root = mapper.createObjectNode();
    root.put("schema", SCHEMA_VERSION);
    ArrayNode education = root.putArray("education");
    for (EducationDto e : nullSafe(p.education())) {
      ObjectNode n = education.addObject();
      n.put("level", e.educationLevel());
      n.put("fieldOfStudy", e.fieldOfStudy());
      n.put("institution", e.institution());
      n.put("startDate", text(e.startDate()));
      n.put("endDate", text(e.endDate()));
    }
    ArrayNode experience = root.putArray("experience");
    for (ExperienceDto e : nullSafe(p.experience())) {
      ObjectNode n = experience.addObject();
      n.put("company", e.company());
      n.put("occupationCode", e.occupationCode());
      n.put("roleTitle", e.roleTitle());
      n.put("from", text(e.from()));
      n.put("to", text(e.to()));
    }
    ArrayNode skills = root.putArray("skills");
    for (SkillDto s : nullSafe(p.skills())) {
      ObjectNode n = skills.addObject();
      n.put("skillCode", s.skillCode());
      n.put("importance", s.importance());
      n.put("skillType", s.skillType());
      n.put("source", s.source());
      n.put("retired", s.retired());
    }
    ArrayNode training = root.putArray("training");
    for (TrainingDto t : nullSafe(p.training())) {
      ObjectNode n = training.addObject();
      n.put("programCode", t.trainingProgramCode());
      n.put("title", t.title());
      n.put("issuer", t.issuer());
      n.put("date", text(t.date()));
    }
    ObjectNode locations = root.putObject("locations");
    location(locations.putObject("current"), p.currentLocation());
    location(locations.putObject("permanent"), p.permanentLocation());
    preferences(root.putObject("preferences"), p.preferences());
    return root;
  }

  private static void location(ObjectNode node, LocationDto l) {
    node.put("governorate", l == null ? null : l.governorate());
    node.put("locality", l == null ? null : l.locality());
  }

  private static void preferences(ObjectNode node, PreferencesDto p) {
    if (p == null) {
      return;
    }
    strings(node.putArray("jobTypes"), p.jobTypes());
    strings(node.putArray("industryCodes"), p.industryCodes());
    ArrayNode preferred = node.putArray("locations");
    for (LocationDto l : nullSafe(p.locations())) {
      location(preferred.addObject(), l);
    }
    node.put("salaryMin", p.salaryMin());
    node.put("salaryMax", p.salaryMax());
    node.put("currency", p.currency());
    strings(node.putArray("workArrangements"), p.workArrangements());
  }

  private static void strings(ArrayNode array, List<String> values) {
    nullSafe(values).forEach(array::add);
  }

  private static <T> List<T> nullSafe(List<T> list) {
    return list == null ? List.of() : list;
  }

  private static String text(Object value) {
    return value == null ? null : value.toString();
  }
}

package org.jobsite.cvjobanalysis.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.junit.jupiter.api.Test;

/** T-BC09-U49: integration events carry ids and counts only (INV-BC09-19). */
class EventPayloadTest {

  private static final Set<String> FORBIDDEN = Set.of("rawValue", "correctedValue", "value");

  private static final List<Class<?>> EVENTS =
      List.of(
          ResumeParsed.class,
          ResumeParsingFailed.class,
          SeekerMatchingProfileUpdated.class,
          JobRequirementProfileUpdated.class);

  @Test
  void resumeParsedComponentsAreExact() {
    List<String> names = new ArrayList<>();
    for (RecordComponent c : ResumeParsed.class.getRecordComponents()) {
      names.add(c.getName());
    }
    assertThat(names)
        .containsExactly(
            "jobSeekerId",
            "resumeId",
            "parsedResumeId",
            "detectedLanguage",
            "taxonomyVersion",
            "fieldCount",
            "needsReviewCount");
  }

  @Test
  void noEventCarriesFieldValues() {
    for (Class<?> event : EVENTS) {
      assertThat(event.isRecord()).isTrue();
      inspect(event, new java.util.HashSet<>());
    }
  }

  private static void inspect(Class<?> type, Set<Class<?>> visited) {
    if (!type.isRecord() || !visited.add(type)) {
      return;
    }
    for (RecordComponent c : type.getRecordComponents()) {
      if (c.getType() == String.class) {
        assertThat(FORBIDDEN)
            .as(type.getSimpleName() + "." + c.getName())
            .doesNotContain(c.getName());
      }
      inspect(c.getType(), visited);
      Type generic = c.getGenericType();
      if (generic instanceof ParameterizedType pt) {
        for (Type arg : pt.getActualTypeArguments()) {
          if (arg instanceof Class<?> k) {
            inspect(k, visited);
          }
        }
      }
    }
  }
}

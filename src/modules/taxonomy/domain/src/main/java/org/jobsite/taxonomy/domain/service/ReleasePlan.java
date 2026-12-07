package org.jobsite.taxonomy.domain.service;

import java.util.List;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReleaseChange;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.TrainingProgram;

/**
 * The outcome of {@link ReleaseApplier#apply}: the release changes in proposal order and every item
 * aggregate the release changed, to be saved in the publish transaction (G-XQ-19). Skills that
 * retire or lose synonyms come first, so a synonym moving to another skill is freed before it is
 * claimed again ({@code ux_synonym_active}).
 *
 * @param changes one change per proposal, in proposal order
 * @param skills changed skills
 * @param occupations changed occupations
 * @param trainingPrograms changed training programs
 * @param referenceLists changed reference lists
 */
public record ReleasePlan(
    List<ReleaseChange> changes,
    List<Skill> skills,
    List<Occupation> occupations,
    List<TrainingProgram> trainingPrograms,
    List<ReferenceList> referenceLists) {

  public ReleasePlan {
    changes = List.copyOf(changes);
    skills = List.copyOf(skills);
    occupations = List.copyOf(occupations);
    trainingPrograms = List.copyOf(trainingPrograms);
    referenceLists = List.copyOf(referenceLists);
  }
}

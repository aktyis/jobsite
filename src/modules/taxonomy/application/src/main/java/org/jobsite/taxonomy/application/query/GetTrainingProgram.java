package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;

/** A training program by code, RETIRED included (BC-02 §10 GetItem(TRAINING_PROGRAM)). */
public record GetTrainingProgram(String code) implements Query<TrainingProgramView> {}

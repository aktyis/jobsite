package org.jobsite.taxonomy.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;

/** Training program search by label (BC-02 §10). */
public record SearchTrainingPrograms(String q, Language lang, int limit, boolean includeRetired)
    implements Query<List<TrainingProgramView>> {}

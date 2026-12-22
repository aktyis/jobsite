package org.jobsite.cvjobanalysis.domain.port;

import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/** A confirmed training item; the code is null for a free-text title. */
public record TrainingRef(TrainingProgramCode code, String title) {}

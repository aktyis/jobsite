package org.jobsite.taxonomy.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/** Propose adding a training program (BC-02 §10 ProposeAddTrainingProgram). */
public record ProposeAddTrainingProgramCommand(
    String code, String labelAr, String labelEn, String provider, Actor actor)
    implements Command<ProposedChangeId> {}

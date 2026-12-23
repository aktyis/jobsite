package org.jobsite.cvjobanalysis.domain.port;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.cvjobanalysis.domain.model.ExperiencePeriod;

/** Confirmed data of one seeker, in BC-09's own shape. */
public record ConfirmedSeekerData(
    JobSeekerId id,
    boolean eligibleForMatching,
    long profileRevision,
    List<SeekerSkill> skills,
    List<String> educationLevelCodes,
    List<TrainingRef> training,
    List<ExperiencePeriod> experience,
    Location currentLocation,
    SeekerPreferences preferences) {}

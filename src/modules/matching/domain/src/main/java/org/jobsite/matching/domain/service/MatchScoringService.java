package org.jobsite.matching.domain.service;

import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.ScoringInput;
import org.jobsite.matching.domain.model.ScoringResult;

/** Calculate Match Score: a pure function of the inputs, no I/O (INV-BC11-29). */
public interface MatchScoringService {

  ScoringResult calculate(
      ScoringInput seeker, JobRequirementProfile job, int jobProfileVersion, PolicyVersion policy);
}

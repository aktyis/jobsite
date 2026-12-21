package org.jobsite.jobseekerprofile.application.query;

import org.jobsite.jobseekerprofile.domain.policy.UploadRules;

/** Upload limits as BC-03 reports them. */
public record UploadRulesDto(UploadRules resume, UploadRules supplementary) {}

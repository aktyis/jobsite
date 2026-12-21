package org.jobsite.jobseekerprofile.application;

import java.net.URI;
import java.time.Clock;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.jobseekerprofile.application.process.DeletionMetrics;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionTimeoutPolicy;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;
import org.jobsite.jobseekerprofile.domain.port.IdentityProvisioning;
import org.jobsite.jobseekerprofile.domain.port.ParsedResumeSource;
import org.jobsite.jobseekerprofile.domain.port.PublicLinkTokenGenerator;
import org.jobsite.jobseekerprofile.domain.port.TaxonomyReader;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;
import org.jobsite.jobseekerprofile.domain.repository.RetiredSkillTaskRepository;

/** Everything the BC-04 handlers need (Foundations §5.6; seam TS-1). */
public record JobSeekerProfileDependencies(
    JobSeekerRepository seekers,
    AccountDeletionRepository deletions,
    RetiredSkillTaskRepository retiredSkillTasks,
    IdentityProvisioning identity,
    TaxonomyReader taxonomy,
    DocumentStore documents,
    ParsedResumeSource parsedResumes,
    PublicLinkTokenGenerator tokens,
    DeletionMetrics metrics,
    AccountDeletionTimeoutPolicy deletionTimeouts,
    URI publicProfileBaseUrl,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {}

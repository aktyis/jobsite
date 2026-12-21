package org.jobsite.jobseekerprofile.application.command;

import java.io.InputStream;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.buildingblocks.application.Command;

/** Uploads a new current CV (US-09). */
public record UploadResumeCommand(JobSeekerId jobSeekerId, String fileName, String contentType, long sizeBytes, InputStream content) implements Command<ResumeId> {}

package org.jobsite.backoffice.application.command;

import java.time.Instant;
import org.jobsite.backoffice.domain.model.AdminReportType;
import org.jobsite.backoffice.domain.model.ReportTable;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Generates one report and audits the download. */
public record GenerateAdminReport(AdminReportType type, Instant from, Instant to, Actor actor)
    implements Command<ReportTable> {}

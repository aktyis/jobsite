package org.jobsite.backoffice.application.command;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.CommandHandler;

/** All command handlers of BC-14, grouped by slice. */
public final class BackOfficeCommands {

  private BackOfficeCommands() {}

  public static List<CommandHandler<?, ?>> handlers(AdminCommandSupport support) {
    List<CommandHandler<?, ?>> all = new ArrayList<>();
    all.addAll(EmployerVerificationCommands.handlers(support));
    all.addAll(AccountCommands.handlers(support));
    all.addAll(PolicyTaxonomyPartnerCommands.handlers(support));
    all.add(new UpdateSystemSettingHandler(support));
    all.add(new ModerateJobPostingHandler(support));
    all.add(new GenerateAdminReportHandler(support));
    all.add(new GetVerificationDocumentUrlHandler(support));
    all.add(new RetryAdminFollowUpHandler(support));
    return all;
  }
}

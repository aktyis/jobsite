package org.jobsite.documentlanguage.application;

import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.documentlanguage.application.command.DeleteDocumentHandler;
import org.jobsite.documentlanguage.application.command.ExtractTextHandler;
import org.jobsite.documentlanguage.application.command.IssueSignedUrlHandler;
import org.jobsite.documentlanguage.application.command.PurgeSeekerDocumentsHandler;
import org.jobsite.documentlanguage.application.command.StoreDocumentHandler;
import org.jobsite.documentlanguage.application.command.TranslateTextHandler;
import org.jobsite.documentlanguage.application.query.GetDocumentMetadataHandler;
import org.jobsite.documentlanguage.application.query.GetPublicUrlHandler;
import org.jobsite.documentlanguage.application.query.GetUploadPolicyHandler;
import org.jobsite.documentlanguage.application.query.ListUploadPoliciesHandler;
import org.jobsite.documentlanguage.application.query.ReadPublicContentHandler;
import org.jobsite.documentlanguage.application.query.ReadSignedContentHandler;
import org.jobsite.documentlanguage.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.TextExtractor;
import org.jobsite.documentlanguage.contracts.api.Translator;

/** The single place BC-03 handlers are constructed (Foundations §5.6; seam TS-2). */
public final class DocumentLanguageApplicationModule {

  public static final ModuleId MODULE = new ModuleId("document-language");

  private DocumentLanguageApplicationModule() {}

  public static HandlerSet handlers(DocumentLanguageDependencies deps) {
    return new HandlerSet(
        MODULE,
        List.of(
            new StoreDocumentHandler(deps),
            new DeleteDocumentHandler(deps),
            new IssueSignedUrlHandler(deps),
            new ExtractTextHandler(deps),
            new TranslateTextHandler(deps)),
        List.of(
            new GetUploadPolicyHandler(deps),
            new ListUploadPoliciesHandler(deps),
            new GetDocumentMetadataHandler(deps),
            new GetPublicUrlHandler(deps),
            new ReadPublicContentHandler(deps),
            new ReadSignedContentHandler(deps)),
        List.of(new OnAccountDeletionRequested(new PurgeSeekerDocumentsHandler(deps), deps)));
  }

  /** The public {@link DocumentStore} over the buses. */
  public static DocumentStore documentStore(CommandBus commands, QueryBus queries) {
    return new DocumentStoreService(commands, queries);
  }

  public static TextExtractor textExtractor(CommandBus commands) {
    return new TextExtractionService(commands);
  }

  public static Translator translator(CommandBus commands) {
    return new TranslationService(commands);
  }
}

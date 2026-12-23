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
    PurgeSeekerDocumentsHandler purge =
        new PurgeSeekerDocumentsHandler(deps.documents(), deps.blobStorage(), deps.clock());
    return new HandlerSet(
        MODULE,
        List.of(
            new StoreDocumentHandler(
                deps.documents(),
                deps.blobStorage(),
                deps.contentTypeDetector(),
                deps.uploadPolicies(),
                deps.clock(),
                deps.ids()),
            new DeleteDocumentHandler(deps.documents(), deps.blobStorage(), deps.clock()),
            new IssueSignedUrlHandler(deps.documents(), deps.signedUrlIssuer(), deps.clock()),
            new ExtractTextHandler(
                deps.documents(), deps.blobStorage(), deps.textExtractionEngine()),
            new TranslateTextHandler(deps.translationEngine())),
        List.of(
            new GetUploadPolicyHandler(deps.uploadPolicies()),
            new ListUploadPoliciesHandler(deps.uploadPolicies()),
            new GetDocumentMetadataHandler(deps.documents()),
            new GetPublicUrlHandler(deps.documents(), deps.publicUrlBuilder()),
            new ReadPublicContentHandler(deps.documents(), deps.blobStorage()),
            new ReadSignedContentHandler(
                deps.documents(), deps.blobStorage(), deps.signedUrlIssuer(), deps.clock())),
        List.of(new OnAccountDeletionRequested(purge, deps.events(), deps.clock())));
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

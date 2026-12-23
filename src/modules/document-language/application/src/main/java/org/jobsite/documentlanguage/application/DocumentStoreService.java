package org.jobsite.documentlanguage.application;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.application.command.DeleteDocument;
import org.jobsite.documentlanguage.application.command.IssueSignedUrl;
import org.jobsite.documentlanguage.application.command.StoreDocument;
import org.jobsite.documentlanguage.application.query.GetDocumentMetadata;
import org.jobsite.documentlanguage.application.query.GetPublicUrl;
import org.jobsite.documentlanguage.application.query.GetUploadPolicy;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;

/** {@link DocumentStore} over the buses (K-47 provider rule, plan rule 3). */
final class DocumentStoreService implements DocumentStore {

  private final CommandBus commands;
  private final QueryBus queries;

  DocumentStoreService(CommandBus commands, QueryBus queries) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public Result<StoredDocumentView> store(StoreDocumentRequest request) {
    return commands.send(new StoreDocument(request));
  }

  @Override
  public Optional<StoredDocumentView> find(DocumentId id) {
    return queries.ask(new GetDocumentMetadata(id)).value();
  }

  @Override
  public Result<SignedUrlView> signedUrl(DocumentId id, Duration ttl) {
    return commands.send(new IssueSignedUrl(id, ttl));
  }

  @Override
  public Result<URI> publicUrl(DocumentId id) {
    return queries.ask(new GetPublicUrl(id));
  }

  @Override
  public Result<Void> delete(DocumentId id) {
    return commands.send(new DeleteDocument(id));
  }

  @Override
  public UploadPolicyView uploadPolicy(DocumentPurpose purpose) {
    return queries.ask(new GetUploadPolicy(purpose)).value();
  }
}

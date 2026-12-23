package org.jobsite.jobdiscovery.integration.support;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;

/** Fake of the BC-03 {@link DocumentStore}: only {@code publicUrl} is used by BC-12. */
public final class FakeUpstreamDocumentStore implements DocumentStore {

  public static URI urlOf(DocumentId id) {
    return URI.create("https://cdn.test/" + id.value());
  }

  @Override
  public Result<URI> publicUrl(DocumentId id) {
    return Result.success(urlOf(id));
  }

  @Override
  public Result<StoredDocumentView> store(StoreDocumentRequest request) {
    throw new UnsupportedOperationException("not used by BC-12");
  }

  @Override
  public Optional<StoredDocumentView> find(DocumentId id) {
    throw new UnsupportedOperationException("not used by BC-12");
  }

  @Override
  public Result<SignedUrlView> signedUrl(DocumentId id, Duration ttl) {
    throw new UnsupportedOperationException("not used by BC-12");
  }

  @Override
  public Result<Void> delete(DocumentId id) {
    throw new UnsupportedOperationException("not used by BC-12");
  }

  @Override
  public UploadPolicyView uploadPolicy(DocumentPurpose purpose) {
    throw new UnsupportedOperationException("not used by BC-12");
  }
}

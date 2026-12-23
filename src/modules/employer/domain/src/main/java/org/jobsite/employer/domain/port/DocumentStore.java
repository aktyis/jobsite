package org.jobsite.employer.domain.port;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.SignedUrl;
import org.jobsite.employer.domain.policy.UploadRules;

/** BC-03 document store as BC-05 sees it (package §9.2). */
public interface DocumentStore {

  Result<DocumentId> store(
      EmployerId owner,
      CompanyFilePurpose purpose,
      String fileName,
      String contentType,
      InputStream content,
      long sizeBytes);

  Result<SignedUrl> signedUrl(DocumentId id, Duration ttl);

  /** Logo and images only (XR-18). */
  Result<URI> publicUrl(DocumentId id);

  Result<Void> delete(DocumentId id);

  /** The BC-03 upload policy of the purpose (XR-33); may throw when BC-03 is unavailable. */
  UploadRules uploadRules(CompanyFilePurpose purpose);
}

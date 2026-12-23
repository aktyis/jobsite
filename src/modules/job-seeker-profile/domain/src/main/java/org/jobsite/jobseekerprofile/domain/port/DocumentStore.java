package org.jobsite.jobseekerprofile.domain.port;

import java.io.InputStream;
import java.time.Duration;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.jobsite.jobseekerprofile.domain.model.SignedUrl;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;

/** BC-03 file storage (package §7.1). */
public interface DocumentStore {

  Result<DocumentId> store(
      JobSeekerId owner,
      SeekerDocumentPurpose purpose,
      String fileName,
      String contentType,
      InputStream content,
      long sizeBytes);

  Result<SignedUrl> signedUrl(DocumentId id, Duration ttl);

  Result<Void> delete(DocumentId id);

  /** The current limits; BC-03 is the single source (G-XQ-21). */
  UploadRules uploadRules(SeekerDocumentPurpose purpose);
}

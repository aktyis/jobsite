package org.jobsite.documentlanguage.api.dto;

import java.util.List;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;

/** Upload policy of one purpose (package §12). */
public record UploadPolicyResponse(
    String purpose,
    List<String> allowedContentTypes,
    List<String> allowedExtensions,
    long maxSizeBytes,
    Integer maxFilesPerOwner) {

  public static UploadPolicyResponse from(UploadPolicyView v) {
    return new UploadPolicyResponse(
        v.purpose().name(),
        v.allowedContentTypes(),
        v.allowedExtensions(),
        v.maxSizeBytes(),
        v.maxFilesPerOwner());
  }
}

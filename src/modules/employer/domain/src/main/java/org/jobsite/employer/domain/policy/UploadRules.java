package org.jobsite.employer.domain.policy;

import java.util.List;
import java.util.Locale;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.EmployerErrors;

/** The BC-03 upload policy of one purpose (XR-33): allowed content types and maximum size. */
public record UploadRules(List<String> allowedContentTypes, long maxBytes) {

  public UploadRules {
    allowedContentTypes = List.copyOf(allowedContentTypes);
  }

  /** {@code _UNSUPPORTED_FILE_TYPE} or {@code _FILE_TOO_LARGE} (INV-14). */
  public Result<Void> check(String contentType, long sizeBytes) {
    String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
    if (!allowedContentTypes.contains(type)) {
      return Result.failure(EmployerErrors.unsupportedFileType());
    }
    if (sizeBytes > maxBytes) {
      return Result.failure(EmployerErrors.fileTooLarge());
    }
    return Result.success();
  }
}

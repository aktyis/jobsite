package org.jobsite.documentlanguage.domain.policy;

import java.util.List;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Configured override of one purpose's policy ({@code
 * jobsite.document-language.upload-policies.<purpose>.*}); {@code null} keeps the default.
 *
 * @param allowedContentTypes replacement content types, or {@code null}
 * @param allowedExtensions replacement display extensions, or {@code null}
 * @param maxSizeBytes replacement size limit, or {@code null}
 * @param maxFilesPerOwner replacement file count limit, or {@code null}
 */
public record UploadPolicyOverride(
    List<String> allowedContentTypes,
    List<String> allowedExtensions,
    Long maxSizeBytes,
    Integer maxFilesPerOwner)
    implements ValueObject {}

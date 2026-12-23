package org.jobsite.documentlanguage.contracts.api;

import java.util.List;

/**
 * Upload limits of one purpose (G-XQ-21).
 *
 * @param purpose document purpose
 * @param allowedContentTypes allowed (detected) content types
 * @param allowedExtensions allowed extensions, for display
 * @param maxSizeBytes maximum size in bytes
 * @param maxFilesPerOwner maximum files per owner; {@code null} = no limit (enforced by the owner)
 * @param publicReadable whether documents of this purpose have a public URL
 */
public record UploadPolicyView(
    DocumentPurpose purpose,
    List<String> allowedContentTypes,
    List<String> allowedExtensions,
    long maxSizeBytes,
    Integer maxFilesPerOwner,
    boolean publicReadable) {}

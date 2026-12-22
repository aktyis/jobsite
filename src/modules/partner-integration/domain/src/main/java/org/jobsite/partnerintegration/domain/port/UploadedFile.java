package org.jobsite.partnerintegration.domain.port;

/** A partner file uploaded by the partner user or an administrator. */
public record UploadedFile(String fileName, String contentType, byte[] content)
    implements FeedSource {}

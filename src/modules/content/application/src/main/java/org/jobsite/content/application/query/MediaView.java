package org.jobsite.content.application.query;

import java.net.URI;
import org.jobsite.content.domain.model.MediaType;

/**
 * Served media item; a PLACEHOLDER has {@code url = null}.
 *
 * @param type type
 * @param url address
 * @param altText alternative text
 * @param captionsUrl captions
 * @param transcript transcript
 */
public record MediaView(
    MediaType type, URI url, String altText, URI captionsUrl, String transcript) {}

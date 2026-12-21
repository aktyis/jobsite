package org.jobsite.content.api.dto;

import java.net.URI;

/**
 * A served media item; {@code PLACEHOLDER} has no URL.
 *
 * @param type IMAGE, VIDEO, EMBED or PLACEHOLDER
 * @param url address (http(s))
 * @param altText alternative text (plain text)
 * @param captionsUrl captions (http(s))
 * @param transcript transcript (plain text)
 */
public record MediaResponse(
    String type, URI url, String altText, URI captionsUrl, String transcript) {}

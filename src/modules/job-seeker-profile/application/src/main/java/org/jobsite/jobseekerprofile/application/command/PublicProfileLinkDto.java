package org.jobsite.jobseekerprofile.application.command;

import java.net.URI;

/** The new public link: token, absolute URL and the QR payload (the URL itself). */
public record PublicProfileLinkDto(String token, URI url, String qrPayload) {}

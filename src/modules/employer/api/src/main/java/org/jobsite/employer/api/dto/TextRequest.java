package org.jobsite.employer.api.dto;

/** User text with its language code ({@code ar}/{@code en}). */
public record TextRequest(String text, String language) {}

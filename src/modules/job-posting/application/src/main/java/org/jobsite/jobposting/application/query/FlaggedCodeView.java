package org.jobsite.jobposting.application.query;

/** A retired code the posting still carries; {@code codeType} is SKILL or OCCUPATION. */
public record FlaggedCodeView(String codeType, String code, long retiredInVersion) {}

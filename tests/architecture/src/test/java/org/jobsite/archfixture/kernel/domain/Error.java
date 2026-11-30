package org.jobsite.archfixture.kernel.domain;

public record Error(String code, String message, ErrorKind kind) {}

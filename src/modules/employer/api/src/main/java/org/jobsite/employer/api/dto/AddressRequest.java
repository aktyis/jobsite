package org.jobsite.employer.api.dto;

/** An address in a profile request. */
public record AddressRequest(String governorate, String locality, String line) {}

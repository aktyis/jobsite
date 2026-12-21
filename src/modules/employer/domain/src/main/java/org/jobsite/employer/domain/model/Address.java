package org.jobsite.employer.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** Postal location of a company (governorate, locality, street line). */
public record Address(String governorate, String locality, String line) implements ValueObject {}

package org.jobsite.cvjobanalysis.domain.port;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/** Confirmed job preferences of a seeker; unknown salary is null. */
public record SeekerPreferences(
    List<Location> locations,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    Currency currency,
    Set<WorkArrangement> arrangements) {}

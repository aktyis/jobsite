package org.jobsite.jobposting.domain.policy;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.ContractType;

/** G-XQ-38: contract type to Schema.org employment type and back (other values map to none). */
public final class EmploymentTypeMapping {

  private EmploymentTypeMapping() {}

  public static String toSchemaOrg(ContractType type) {
    return switch (type) {
      case FULL_TIME -> "FULL_TIME";
      case PART_TIME -> "PART_TIME";
      case TRAINING -> "INTERN";
      case PROJECT_BASED -> "CONTRACTOR";
    };
  }

  public static Optional<ContractType> fromSchemaOrg(String value) {
    if (value == null) {
      return Optional.empty();
    }
    return switch (value) {
      case "FULL_TIME" -> Optional.of(ContractType.FULL_TIME);
      case "PART_TIME" -> Optional.of(ContractType.PART_TIME);
      case "INTERN" -> Optional.of(ContractType.TRAINING);
      case "CONTRACTOR" -> Optional.of(ContractType.PROJECT_BASED);
      default -> Optional.empty();
    };
  }
}

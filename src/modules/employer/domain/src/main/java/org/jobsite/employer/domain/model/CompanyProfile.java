package org.jobsite.employer.domain.model;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * The editable company profile (package §5.1). {@code name} is set in Step 1, the rest in Step 2
 * or by a profile update; logo and images are kept on {@link Employer}.
 */
public record CompanyProfile(
    String name,
    UserText description,
    String industryCode,
    String companySizeCode,
    Address address,
    URI website)
    implements ValueObject {

  public CompanyProfile {
    Objects.requireNonNull(name, "name");
  }

  /** The names of the fields that differ from {@code other} (#21c {@code changedFields}). */
  public List<String> changedFields(CompanyProfile other) {
    List<String> changed = new ArrayList<>();
    if (!name.equals(other.name)) {
      changed.add("name");
    }
    if (!Objects.equals(description, other.description)) {
      changed.add("description");
    }
    if (!Objects.equals(industryCode, other.industryCode)) {
      changed.add("industry");
    }
    if (!Objects.equals(companySizeCode, other.companySizeCode)) {
      changed.add("companySize");
    }
    if (!Objects.equals(address, other.address)) {
      changed.add("address");
    }
    if (!Objects.equals(website, other.website)) {
      changed.add("website");
    }
    return changed;
  }
}

package org.jobsite.employer.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * The public company profile (package §9.3).
 *
 * @param employerId the employer
 * @param name company name
 * @param description company description
 * @param descriptionLanguage language code of the description
 * @param industryCode {@code INDUSTRY} reference code
 * @param companySizeCode {@code COMPANY_SIZE} reference code
 * @param governorate governorate code
 * @param locality locality code, may be {@code null}
 * @param website website, may be {@code null}
 * @param logoDocumentId logo document, may be {@code null}
 * @param imageDocumentIds gallery images
 * @param verifiedBadge whether the Verified Employer badge is shown
 * @param status employer status name
 */
public record EmployerPublicProfile(
    EmployerId employerId,
    String name,
    String description,
    String descriptionLanguage,
    String industryCode,
    String companySizeCode,
    String governorate,
    String locality,
    String website,
    DocumentId logoDocumentId,
    List<DocumentId> imageDocumentIds,
    boolean verifiedBadge,
    String status) {}

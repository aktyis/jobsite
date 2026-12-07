package org.jobsite.documentlanguage.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;

/** The upload policies of all purposes (package §12 list endpoint). */
public record ListUploadPolicies() implements Query<List<UploadPolicyView>> {}

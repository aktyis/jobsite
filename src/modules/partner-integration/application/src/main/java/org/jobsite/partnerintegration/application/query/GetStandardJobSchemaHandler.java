package org.jobsite.partnerintegration.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.partnerintegration.domain.model.RequiredFieldsPolicy;
import org.jobsite.partnerintegration.domain.model.StandardSchema;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;
import org.jobsite.partnerintegration.domain.port.OnboardingGuideLink;

/** Combines BC-07's field list with the BC-06 guide link; HIRING_ORGANIZATION_NAME is optional. */
public final class GetStandardJobSchemaHandler
    implements QueryHandler<GetStandardJobSchemaQuery, StandardJobSchemaView> {

  private final JobSchemaCompliancePort schema;
  private final OnboardingGuideLink guide;

  public GetStandardJobSchemaHandler(JobSchemaCompliancePort schema, OnboardingGuideLink guide) {
    this.schema = Objects.requireNonNull(schema, "schema");
    this.guide = Objects.requireNonNull(guide, "guide");
  }

  @Override
  public Class<GetStandardJobSchemaQuery> queryType() {
    return GetStandardJobSchemaQuery.class;
  }

  @Override
  public Result<StandardJobSchemaView> handle(GetStandardJobSchemaQuery q) {
    StandardSchema standard = schema.standardSchema();
    Language lang = q.language();
    var fields =
        standard.fields().stream()
            .map(s ->
                new StandardFieldView(
                    s.field(),
                    s.schemaOrgProperty(),
                    lang == Language.AR ? s.descriptionAr() : s.descriptionEn(),
                    RequiredFieldsPolicy.isRequired(s.field(), standard),
                    s.validationRule()))
            .toList();
    return Result.success(
        new StandardJobSchemaView(fields, guide.findOnboardingGuide(lang).orElse(null)));
  }
}

package org.jobsite.jobposting.domain.policy;

import java.util.List;

/**
 * The standard job schema (US-50 AC1): one definition per {@code CanonicalJobPosting} component,
 * the property name equal to the component name (BC-08 Q-BC08-P03). {@code jobLocation} is required
 * for both sources and {@code jobLocationType} is optional (P3-BC08-N2).
 */
public final class StandardJobSchema {

  private static final List<StandardFieldDefinition> FIELDS =
      List.of(
          new StandardFieldDefinition(
              "title", "title", "Job title", "المسمى الوظيفي", true, true, "1..200 characters"),
          new StandardFieldDefinition(
              "description",
              "description",
              "Job description",
              "وصف الوظيفة",
              true,
              true,
              "1..10000 characters"),
          new StandardFieldDefinition(
              "inLanguage",
              "inLanguage",
              "Language of the advert",
              "لغة الإعلان",
              false,
              false,
              "ar or en"),
          new StandardFieldDefinition(
              "datePosted",
              "datePosted",
              "Date the job was posted",
              "تاريخ نشر الوظيفة",
              true,
              true,
              "ISO date"),
          new StandardFieldDefinition(
              "validThrough",
              "validThrough",
              "Last day the job is open",
              "آخر يوم للتقديم",
              true,
              true,
              "after datePosted"),
          new StandardFieldDefinition(
              "employmentType",
              "employmentType",
              "Employment type",
              "نوع التوظيف",
              true,
              true,
              "at least one Schema.org value"),
          new StandardFieldDefinition(
              "hiringOrganizationName",
              "hiringOrganization.name",
              "Name of the hiring organisation",
              "اسم الجهة المشغلة",
              false,
              true,
              "non-blank"),
          new StandardFieldDefinition(
              "jobLocation",
              "jobLocation",
              "Governorate and locality of the job",
              "محافظة ومنطقة العمل",
              true,
              true,
              "jobLocation or TELECOMMUTE"),
          new StandardFieldDefinition(
              "jobLocationType",
              "jobLocationType",
              "TELECOMMUTE for remote jobs",
              "TELECOMMUTE للوظائف عن بعد",
              false,
              false,
              "TELECOMMUTE"),
          new StandardFieldDefinition(
              "occupationalCategory",
              "occupationalCategory",
              "Occupation code",
              "رمز المهنة",
              false,
              false,
              "active taxonomy code"),
          new StandardFieldDefinition(
              "skills",
              "skills",
              "Skill codes",
              "رموز المهارات",
              false,
              false,
              "active taxonomy codes"),
          new StandardFieldDefinition(
              "educationRequirements",
              "educationRequirements",
              "Education level code",
              "رمز المستوى التعليمي",
              false,
              false,
              "active reference code"),
          new StandardFieldDefinition(
              "experienceMinYears",
              "experienceRequirements.minimum",
              "Minimum years of experience",
              "الحد الأدنى لسنوات الخبرة",
              false,
              false,
              "0 or more, at most the maximum"),
          new StandardFieldDefinition(
              "experienceMaxYears",
              "experienceRequirements.maximum",
              "Maximum years of experience",
              "الحد الأقصى لسنوات الخبرة",
              false,
              false,
              "0 or more"),
          new StandardFieldDefinition(
              "baseSalaryMin",
              "baseSalary.minValue",
              "Minimum salary",
              "الحد الأدنى للراتب",
              false,
              false,
              "0 or more, at most the maximum"),
          new StandardFieldDefinition(
              "baseSalaryMax",
              "baseSalary.maxValue",
              "Maximum salary",
              "الحد الأقصى للراتب",
              false,
              false,
              "0 or more"),
          new StandardFieldDefinition(
              "salaryCurrency",
              "baseSalary.currency",
              "Salary currency (ISO 4217)",
              "عملة الراتب",
              false,
              false,
              "three letters"),
          new StandardFieldDefinition(
              "totalJobOpenings",
              "totalJobOpenings",
              "Number of openings",
              "عدد الشواغر",
              false,
              false,
              "1 or more"),
          new StandardFieldDefinition(
              "url",
              "url",
              "Link to the advert on the partner site",
              "رابط الإعلان لدى الشريك",
              false,
              true,
              "absolute http(s) URL"),
          new StandardFieldDefinition(
              "identifier",
              "identifier",
              "The partner's own reference of the job",
              "مرجع الشريك للوظيفة",
              false,
              true,
              "1..255 characters"));

  private StandardJobSchema() {}

  public static List<StandardFieldDefinition> fields() {
    return FIELDS;
  }
}

package org.jobsite.content.acceptance.support;

import static org.jobsite.buildingblocks.sharedkernel.Language.AR;
import static org.jobsite.buildingblocks.sharedkernel.Language.EN;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.ContextHelp;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.MediaItem;
import org.jobsite.content.domain.model.MediaType;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PolicyPage;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.jobsite.content.domain.model.PublicationStatus;
import org.jobsite.content.domain.model.TourStep;

/**
 * The package §13.2 data set, built in code (Q-BC06-PL-05): drafts, unpublished and retired items,
 * AR-only and EN-only versions, a three-year-old article, videos with and without captions or
 * transcript, allow-listed and foreign embeds, featured picks P1–P6 (U10), and a help/news slug
 * collision {@code x} (A21). The clock starts at {@link #T0}; all instants are relative to it.
 */
public final class ContentFixtures {

  public static final Instant T0 = Instant.parse("2026-12-08T10:00:00Z");
  public static final URI PUBLIC_BASE_URL = URI.create("https://jobsite.example");
  public static final Set<String> EMBED_HOSTS =
      Set.of("www.youtube.com", "www.youtube-nocookie.com");

  // ------------------------------------------------------------------ news (ref = n-1xx)

  public static final String N_VOCATIONAL = "vocational-training-week"; // ALL, -1d
  public static final String N_CV_TIPS = "cv-writing-tips"; // CAREER_ADVICE, ALL, -2d
  public static final String N_ICT_FAIR = "ict-jobs-fair"; // JOB_SEEKER + ICT, -3d
  public static final String N_CONSTRUCTION = "construction-safety-course"; // JOB_SEEKER+CONS, -4d
  public static final String N_EMPLOYER = "employer-hiring-subsidy"; // EMPLOYER, -5d
  public static final String N_INTERVIEW = "interview-preparation"; // CAREER_ADVICE, ALL, -6d
  public static final String N_EN_ONLY = "english-only-update"; // ALL, EN only, -7d
  public static final String N_AR_ONLY = "arabic-only-announcement"; // ALL, AR only, -8d
  public static final String N_RICH = "rich-text-sample"; // ALL, -9d, unsafe HTML + media
  public static final String N_HEBRON_ICT = "hebron-ict-meetup"; // JOB_SEEKER+ICT+PS-HBN, -10d
  public static final String N_COLLISION = "x"; // ALL, -11d, same slug as a help article
  public static final String N_ARCHIVE = "archive-2023-training-launch"; // ALL, 3 years old
  public static final String N_DRAFT = "draft-announcement"; // DRAFT, newest (-12h)
  public static final String N_UNPUBLISHED = "withdrawn-notice"; // UNPUBLISHED (-30min)

  /** Published, EN, audience ALL (the "general" news), newest first. */
  public static final List<String> GENERAL_EN =
      List.of(N_VOCATIONAL, N_CV_TIPS, N_INTERVIEW, N_EN_ONLY, N_RICH, N_COLLISION, N_ARCHIVE);

  /** Role- or sector-targeted published news. */
  public static final List<String> TARGETED =
      List.of(N_ICT_FAIR, N_CONSTRUCTION, N_EMPLOYER, N_HEBRON_ICT);

  // ------------------------------------------------------------------ help (ref = h-2xx)

  public static final String H_OTP = "faq-registration-otp"; // FAQ, ALL, ref h-201
  public static final String H_OTP_REF = "h-201";
  public static final String H_WORKING_HOURS = "labor-law-working-hours"; // LAW_REGULATION, ALL
  public static final String H_WORKING_HOURS_REF = "h-202";
  public static final String H_FIXED_TERM = "contract-types-fixed-term"; // CONTRACT_TYPE
  public static final String H_FIXED_TERM_REF = "h-203";
  public static final String H_POSTING = "posting-a-job"; // HELP, job-posting, EMPLOYER
  public static final String H_PROFILE =
      "building-your-profile"; // HELP, profile, JOB_SEEKER, media
  public static final String H_PROFILE_REF = "h-205";
  public static final String H_PARTNER_API = "partner-api-onboarding"; // HELP, job-posting, PARTNER
  public static final String H_RETIRED =
      "old-labour-law-contract-renewal"; // LAW_REGULATION retired
  public static final String H_RETIRED_REF = "h-207";
  public static final String H_DRAFT = "draft-contract-guide"; // CONTRACT_TYPE DRAFT
  public static final String H_DRAFT_REF = "h-208";
  public static final String H_PARTNER_GUIDE = "partner-onboarding-guide"; // HELP, partners, AR+EN
  public static final String H_EN_ONLY = "employer-guide-en-only"; // HELP, EMPLOYER, EN only
  public static final String H_COLLISION = "x"; // HELP, ALL, same slug as news
  public static final String H_POSTING_FAQ = "job-posting-faq"; // FAQ, job-posting, ALL
  public static final String H_APPLY = "apply-to-a-job"; // HELP, job-posting, JOB_SEEKER

  public static final Instant H_OTP_UPDATED = T0.minus(Duration.ofDays(10));

  // ------------------------------------------------------------------ media

  public static final URI IMAGE_URL = URI.create("https://cdn.jobsite.example/media/chart.png");
  public static final URI YOUTUBE_EMBED = URI.create("https://www.youtube.com/embed/abc123");
  public static final URI FOREIGN_EMBED = URI.create("https://evil.example/embed/x");
  public static final URI VIDEO_CAPTIONED = URI.create("https://cdn.jobsite.example/media/v1.mp4");
  public static final URI VIDEO_CAPTIONS =
      URI.create("https://cdn.jobsite.example/media/v1.ar.vtt");
  public static final URI VIDEO_TRANSCRIBED =
      URI.create("https://cdn.jobsite.example/media/v2.mp4");
  public static final URI VIDEO_BARE = URI.create("https://cdn.jobsite.example/media/v3.mp4");

  /**
   * Body of {@link #N_RICH}: allowed markup plus script, inline handler, allowed and foreign
   * iframe.
   */
  public static final String UNSAFE_HTML =
      "<p>Intro <strong>bold</strong></p>"
          + "<script>alert('x')</script>"
          + "<img src=\"https://cdn.jobsite.example/media/chart.png\" alt=\"Chart\""
          + " onclick=\"steal()\">"
          + "<p onmouseover=\"steal()\">Hover text</p>"
          + "<iframe src=\"https://www.youtube.com/embed/abc123\"></iframe>"
          + "<iframe src=\"https://evil.example/embed/x\"></iframe>"
          // B-1: javascript: URLs (plain, mixed case, entity-encoded) on href / src
          + "<a href=\"javascript:steal()\">Plain js link</a>"
          + "<a href=\"JaVaScRiPt:steal()\">Mixed case js link</a>"
          + "<a href=\"&#106;avascript&#58;steal()\">Encoded js link</a>"
          + "<a href=\"&#x6A;&#x61;vascript:steal()\">Hex encoded js link</a>"
          + "<img src=\"javascript:steal()\" alt=\"js image\">"
          + "<iframe src=\"javascript:steal()\"></iframe>"
          + "<iframe src=\"JAVASCRIPT:steal()\"></iframe>"
          // B-1: plugin tags
          + "<embed src=\"https://evil.example/e.swf\">"
          + "<object data=\"https://evil.example/o\"><param name=\"x\" value=\"y\"></object>"
          // B-1: look-alike allow-listed hosts
          + "<iframe src=\"https://www.youtube.com.evil.example/embed/x\"></iframe>"
          + "<iframe src=\"https://www.youtube.com@evil.example/embed/x\"></iframe>"
          + "<iframe src=\"https://www.youtube-nocookie.com.evil.example/embed/x\"></iframe>"
          + "<iframe src=\"https://evilwww.youtube.com/embed/x\"></iframe>"
          + "<a href=\"https://jobsite.example/help\">Safe link</a>";

  /** B-1: look-alike hosts of the allow-listed embed hosts (must never be exposed). */
  public static final List<URI> LOOKALIKE_EMBEDS =
      List.of(
          URI.create("https://www.youtube.com.evil.example/embed/x"),
          URI.create("https://www.youtube.com@evil.example/embed/x"),
          URI.create("https://www.youtube-nocookie.com.evil.example/embed/x"),
          URI.create("https://evilwww.youtube.com/embed/x"),
          URI.create("javascript:steal()"));

  // ------------------------------------------------------------------ featured picks (U10)

  public static final JobPostingId J1 = job(1);
  public static final JobPostingId J2 = job(2);
  public static final JobPostingId J3 = job(3);
  public static final JobPostingId J4 = job(4);
  public static final JobPostingId J5 = job(5);

  private ContentFixtures() {}

  /** Seeds the complete §13.2 data set. */
  public static void seed(InMemoryContentReader cms) {
    seedNews(cms);
    seedHelp(cms);
    seedContextHelp(cms);
    seedTours(cms);
    seedPolicyPages(cms);
    picksP1toP6().forEach(cms::addPick);
  }

  // ------------------------------------------------------------------ news

  private static void seedNews(InMemoryContentReader cms) {
    bilingual(
        cms,
        "n-101",
        N_VOCATIONAL,
        ArticleKind.NEWS,
        days(1),
        all(),
        "Vocational training week opens",
        "أسبوع التدريب المهني ينطلق",
        "<p>Free courses for young people across the governorates.</p>",
        List.of("training"),
        List.of("vocational"));
    bilingual(
        cms,
        "n-102",
        N_CV_TIPS,
        ArticleKind.CAREER_ADVICE,
        days(2),
        all(),
        "Five tips for a strong CV",
        "خمس نصائح لسيرة ذاتية قوية",
        "<p>Keep it short and specific.</p>",
        List.of("career"),
        List.of("cv"));
    bilingual(
        cms,
        "n-103",
        N_ICT_FAIR,
        ArticleKind.NEWS,
        days(3),
        audience(Set.of(AudienceRole.JOB_SEEKER), Set.of("ICT"), Set.of()),
        "ICT jobs fair next month",
        "معرض وظائف تكنولوجيا المعلومات",
        "<p>Meet software employers.</p>",
        List.of("events"),
        List.of("ict", "fair"));
    bilingual(
        cms,
        "n-104",
        N_CONSTRUCTION,
        ArticleKind.NEWS,
        days(4),
        audience(Set.of(AudienceRole.JOB_SEEKER), Set.of("CONSTRUCTION"), Set.of()),
        "Construction safety course",
        "دورة السلامة في البناء",
        "<p>Certified site safety.</p>",
        List.of("training"),
        List.of("safety"));
    bilingual(
        cms,
        "n-105",
        N_EMPLOYER,
        ArticleKind.NEWS,
        days(5),
        audience(Set.of(AudienceRole.EMPLOYER), Set.of(), Set.of()),
        "Hiring subsidy for employers",
        "دعم التوظيف لأصحاب العمل",
        "<p>Apply before the end of the quarter.</p>",
        List.of("employers"),
        List.of("subsidy"));
    bilingual(
        cms,
        "n-106",
        N_INTERVIEW,
        ArticleKind.CAREER_ADVICE,
        days(6),
        all(),
        "Preparing for an interview",
        "الاستعداد للمقابلة",
        "<p>Practise with a mock interview training session.</p>",
        List.of("career"),
        List.of("interview"));
    cms.addNews(
        news(
            "n-110",
            N_EN_ONLY,
            ArticleKind.NEWS,
            EN,
            Set.of(EN),
            days(7),
            all(),
            "Platform update (English only)",
            "<p>New search filters.</p>",
            List.of("platform"),
            List.of("update"),
            List.of(),
            PublicationStatus.PUBLISHED));
    cms.addNews(
        news(
            "n-111",
            N_AR_ONLY,
            ArticleKind.NEWS,
            AR,
            Set.of(AR),
            days(8),
            all(),
            "إعلان باللغة العربية فقط",
            "<p>تحديث المنصة.</p>",
            List.of("platform"),
            List.of("update"),
            List.of(),
            PublicationStatus.PUBLISHED));
    for (Language l : List.of(EN, AR)) {
      cms.addNews(
          news(
              "n-112",
              N_RICH,
              ArticleKind.NEWS,
              l,
              Set.of(AR, EN),
              days(9),
              all(),
              l == EN ? "Rich text sample" : "نموذج نص منسق",
              UNSAFE_HTML,
              List.of("platform"),
              List.of("media"),
              newsMedia(),
              PublicationStatus.PUBLISHED));
    }
    bilingual(
        cms,
        "n-113",
        N_HEBRON_ICT,
        ArticleKind.NEWS,
        days(10),
        audience(Set.of(AudienceRole.JOB_SEEKER), Set.of("ICT"), Set.of("PS-HBN")),
        "Hebron ICT meetup",
        "لقاء تكنولوجيا المعلومات في الخليل",
        "<p>Local developers meet.</p>",
        List.of("events"),
        List.of("ict"));
    bilingual(
        cms,
        "n-114",
        N_COLLISION,
        ArticleKind.NEWS,
        days(11),
        all(),
        "News item with slug x",
        "خبر بالمعرف x",
        "<p>Collision.</p>",
        List.of("platform"),
        List.of("x"));
    bilingual(
        cms,
        "n-109",
        N_ARCHIVE,
        ArticleKind.NEWS,
        T0.minus(Duration.ofDays(3 * 365 + 1)),
        all(),
        "Training programme launched in 2023",
        "إطلاق برنامج التدريب عام 2023",
        "<p>The first cohort started.</p>",
        List.of("training"),
        List.of("archive"));
    for (Language l : List.of(EN, AR)) {
      cms.addNews(
          news(
              "n-107",
              N_DRAFT,
              ArticleKind.NEWS,
              l,
              Set.of(AR, EN),
              T0.minus(Duration.ofHours(12)),
              all(),
              "Training draft (not published)",
              "<p>Draft training news.</p>",
              List.of("training"),
              List.of("vocational"),
              List.of(),
              PublicationStatus.DRAFT));
      cms.addNews(
          news(
              "n-108",
              N_UNPUBLISHED,
              ArticleKind.CAREER_ADVICE,
              l,
              Set.of(AR, EN),
              T0.minus(Duration.ofMinutes(30)),
              all(),
              "Training notice withdrawn",
              "<p>Withdrawn training notice.</p>",
              List.of("training"),
              List.of("safety"),
              List.of(),
              PublicationStatus.UNPUBLISHED));
    }
  }

  private static List<MediaItem> newsMedia() {
    return List.of(
        new MediaItem(MediaType.IMAGE, IMAGE_URL, "Chart", null, null),
        new MediaItem(MediaType.EMBED, YOUTUBE_EMBED, "Walkthrough", null, null),
        new MediaItem(MediaType.EMBED, FOREIGN_EMBED, "Foreign embed", null, null),
        new MediaItem(MediaType.VIDEO, VIDEO_BARE, "Uncaptioned video", null, null),
        lookalike(0),
        lookalike(1),
        lookalike(2),
        lookalike(3),
        lookalike(4));
  }

  private static MediaItem lookalike(int i) {
    return new MediaItem(MediaType.EMBED, LOOKALIKE_EMBEDS.get(i), "Look-alike " + i, null, null);
  }

  private static void bilingual(
      InMemoryContentReader cms,
      String ref,
      String slug,
      ArticleKind kind,
      Instant publishedAt,
      Audience audience,
      String titleEn,
      String titleAr,
      String body,
      List<String> categories,
      List<String> tags) {
    cms.addNews(
        news(
            ref,
            slug,
            kind,
            EN,
            Set.of(AR, EN),
            publishedAt,
            audience,
            titleEn,
            body,
            categories,
            tags,
            List.of(),
            PublicationStatus.PUBLISHED));
    cms.addNews(
        news(
            ref,
            slug,
            kind,
            AR,
            Set.of(AR, EN),
            publishedAt,
            audience,
            titleAr,
            body,
            categories,
            tags,
            List.of(),
            PublicationStatus.PUBLISHED));
  }

  /** One language version of a news article; summary = "Summary: " + title. */
  public static NewsArticle news(
      String ref,
      String slug,
      ArticleKind kind,
      Language language,
      Set<Language> available,
      Instant publishedAt,
      Audience audience,
      String title,
      String bodyHtml,
      List<String> categories,
      List<String> tags,
      List<MediaItem> media,
      PublicationStatus status) {
    return new NewsArticle(
        new ContentRef(ref),
        slug,
        kind,
        language,
        available,
        title,
        "Summary: " + title,
        bodyHtml,
        categories,
        tags,
        audience,
        media,
        status,
        publishedAt,
        publishedAt);
  }

  /** A published, bilingual-flagged EN news item for ALL (used to add content after warm-up). */
  public static NewsArticle freshNews(String ref, String slug, Instant publishedAt) {
    return news(
        ref,
        slug,
        ArticleKind.NEWS,
        EN,
        Set.of(EN),
        publishedAt,
        all(),
        "Breaking: " + slug,
        "<p>Just published.</p>",
        List.of("platform"),
        List.of("new"),
        List.of(),
        PublicationStatus.PUBLISHED);
  }

  // ------------------------------------------------------------------ help

  private static void seedHelp(InMemoryContentReader cms) {
    help2(
        cms,
        H_OTP_REF,
        H_OTP,
        HelpKind.FAQ,
        "registration",
        Set.of(AudienceRole.ALL),
        "I did not receive the OTP code",
        "لم يصلني رمز التحقق",
        "<p>Wait one minute, then request a new code.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        H_OTP_UPDATED);
    help2(
        cms,
        H_WORKING_HOURS_REF,
        H_WORKING_HOURS,
        HelpKind.LAW_REGULATION,
        "labor-law",
        Set.of(AudienceRole.ALL),
        "Working hours under the Labour Law",
        "ساعات العمل في قانون العمل",
        "<p>Forty-five hours per week.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        days(20));
    help2(
        cms,
        H_FIXED_TERM_REF,
        H_FIXED_TERM,
        HelpKind.CONTRACT_TYPE,
        "contracts",
        Set.of(AudienceRole.JOB_SEEKER, AudienceRole.EMPLOYER),
        "Fixed-term employment contract",
        "عقد العمل محدد المدة",
        "<p>A contract that ends on a set date.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        days(15));
    help2(
        cms,
        "h-204",
        H_POSTING,
        HelpKind.HELP,
        "job-posting",
        Set.of(AudienceRole.EMPLOYER),
        "How to post a job",
        "كيف تنشر وظيفة",
        "<p>Open the job posting form.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        days(12));
    help2(
        cms,
        H_PROFILE_REF,
        H_PROFILE,
        HelpKind.HELP,
        "profile",
        Set.of(AudienceRole.JOB_SEEKER),
        "Building your profile",
        "بناء ملفك الشخصي",
        "<p>Add your skills.</p><script>track()</script>"
            + "<a href=\"jaVascript:track()\">Help js link</a>"
            + "<object data=\"https://evil.example/o\"></object>",
        helpMedia(),
        PublicationStatus.PUBLISHED,
        false,
        days(9));
    help2(
        cms,
        "h-206",
        H_PARTNER_API,
        HelpKind.HELP,
        "job-posting",
        Set.of(AudienceRole.PARTNER),
        "Posting jobs through the partner API",
        "نشر الوظائف عبر واجهة الشركاء",
        "<p>Use your API key.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        days(8));
    help2(
        cms,
        H_RETIRED_REF,
        H_RETIRED,
        HelpKind.LAW_REGULATION,
        "labor-law",
        Set.of(AudienceRole.ALL),
        "Old labour law on contract renewal (retired)",
        "قانون قديم لتجديد عقد العمل",
        "<p>Superseded.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        true,
        days(40));
    help2(
        cms,
        H_DRAFT_REF,
        H_DRAFT,
        HelpKind.CONTRACT_TYPE,
        "contracts",
        Set.of(AudienceRole.ALL),
        "Draft contract guide",
        "دليل عقد مسودة",
        "<p>Not ready.</p>",
        List.of(),
        PublicationStatus.DRAFT,
        false,
        days(1));
    help2(
        cms,
        "h-209",
        H_PARTNER_GUIDE,
        HelpKind.HELP,
        "partners",
        Set.of(AudienceRole.PARTNER),
        "Partner onboarding guide",
        "دليل انضمام الشركاء",
        "<p>Steps for partners.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        days(5));
    cms.addHelp(
        help(
            "h-210",
            H_EN_ONLY,
            HelpKind.HELP,
            "employers",
            Set.of(AudienceRole.EMPLOYER),
            EN,
            Set.of(EN),
            "Employer guide (English only)",
            "<p>For employers.</p>",
            List.of(),
            PublicationStatus.PUBLISHED,
            false,
            days(4)));
    help2(
        cms,
        "h-211",
        H_COLLISION,
        HelpKind.HELP,
        "misc",
        Set.of(AudienceRole.ALL),
        "Help item with slug x",
        "مساعدة بالمعرف x",
        "<p>Collision.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        days(3));
    help2(
        cms,
        "h-212",
        H_POSTING_FAQ,
        HelpKind.FAQ,
        "job-posting",
        Set.of(AudienceRole.ALL),
        "Job posting FAQ",
        "أسئلة شائعة عن نشر الوظائف",
        "<p>Common questions.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        days(6));
    help2(
        cms,
        "h-213",
        H_APPLY,
        HelpKind.HELP,
        "job-posting",
        Set.of(AudienceRole.JOB_SEEKER),
        "How to apply to a job",
        "كيف تتقدم لوظيفة",
        "<p>Press apply.</p>",
        List.of(),
        PublicationStatus.PUBLISHED,
        false,
        days(7));
  }

  private static List<MediaItem> helpMedia() {
    return List.of(
        new MediaItem(MediaType.VIDEO, VIDEO_CAPTIONED, "Profile video", VIDEO_CAPTIONS, null),
        new MediaItem(
            MediaType.VIDEO,
            VIDEO_TRANSCRIBED,
            "Skills video",
            null,
            "Narrator: add your skills one by one."),
        new MediaItem(MediaType.EMBED, YOUTUBE_EMBED, "Interactive guide", null, null),
        new MediaItem(MediaType.VIDEO, VIDEO_BARE, "Uncaptioned video", null, null),
        new MediaItem(MediaType.EMBED, FOREIGN_EMBED, "Foreign embed", null, null),
        lookalike(0),
        lookalike(1),
        lookalike(2),
        lookalike(3),
        lookalike(4));
  }

  private static void help2(
      InMemoryContentReader cms,
      String ref,
      String slug,
      HelpKind kind,
      String topic,
      Set<AudienceRole> roles,
      String titleEn,
      String titleAr,
      String body,
      List<MediaItem> media,
      PublicationStatus status,
      boolean retired,
      Instant updated) {
    cms.addHelp(
        help(
            ref,
            slug,
            kind,
            topic,
            roles,
            EN,
            Set.of(AR, EN),
            titleEn,
            body,
            media,
            status,
            retired,
            updated));
    cms.addHelp(
        help(
            ref,
            slug,
            kind,
            topic,
            roles,
            AR,
            Set.of(AR, EN),
            titleAr,
            body,
            media,
            status,
            retired,
            updated));
  }

  /** One language version of a help article. */
  public static HelpArticle help(
      String ref,
      String slug,
      HelpKind kind,
      String topic,
      Set<AudienceRole> roles,
      Language language,
      Set<Language> available,
      String title,
      String bodyHtml,
      List<MediaItem> media,
      PublicationStatus status,
      boolean retired,
      Instant lastUpdatedAt) {
    return new HelpArticle(
        new ContentRef(ref),
        slug,
        kind,
        topic,
        roles,
        language,
        available,
        title,
        bodyHtml,
        media,
        status,
        retired,
        lastUpdatedAt);
  }

  // ------------------------------------------------------------------ context help, tours, policy

  private static void seedContextHelp(InMemoryContentReader cms) {
    for (Language l : List.of(EN, AR)) {
      cms.addContextHelp(
          new ContextHelp(
              "job-posting-form",
              null,
              l,
              l == EN ? "Posting a job" : "نشر وظيفة",
              "Fill in every required field.",
              new ContentRef("h-204")));
      cms.addContextHelp(
          new ContextHelp(
              "job-posting-form",
              "salaryRange",
              l,
              l == EN ? "Salary range" : "نطاق الراتب",
              "Give a monthly gross range in ILS.",
              null));
    }
  }

  private static void seedTours(InMemoryContentReader cms) {
    for (Language l : List.of(EN, AR)) {
      cms.addTour(
          new GuidedTour(
              "seeker-first-steps",
              AudienceRole.JOB_SEEKER,
              l,
              List.of(
                  new TourStep(2, "search-bar", "Search", "Find jobs."),
                  new TourStep(1, "profile-menu", "Profile", "Complete your profile."),
                  new TourStep(3, "alerts", "Alerts", "Get job alerts."))));
      cms.addTour(
          new GuidedTour(
              "employer-first-steps",
              AudienceRole.EMPLOYER,
              l,
              List.of(
                  new TourStep(2, "post-job", "Post", "Post a job."),
                  new TourStep(1, "company-profile", "Company", "Complete the company profile."))));
      cms.addTour(
          new GuidedTour(
              "help-center-tour",
              AudienceRole.ALL,
              l,
              List.of(new TourStep(1, "help-icon", "Help", "Open help anywhere."))));
      cms.addTour(
          new GuidedTour(
              "partner-console",
              AudienceRole.PARTNER,
              l,
              List.of(new TourStep(1, "api-keys", "API keys", "Create a key."))));
    }
  }

  private static void seedPolicyPages(InMemoryContentReader cms) {
    cms.addPolicyPage(
        new PolicyPage(
            PolicyPageKey.PRIVACY_POLICY,
            AR,
            "سياسة الخصوصية",
            "<p>نجمع بياناتك لغرض التوظيف ونحتفظ بها مدة سنتين.</p>",
            days(30)));
    cms.addPolicyPage(
        new PolicyPage(
            PolicyPageKey.PRIVACY_POLICY,
            EN,
            "Privacy policy",
            "<p>We collect your data for job matching and keep it for two years.</p>"
                + "<script>track()</script><p onclick=\"track()\">Contact the data officer.</p>",
            days(30)));
    cms.addPolicyPage(
        new PolicyPage(
            PolicyPageKey.COOKIE_POLICY,
            AR,
            "سياسة ملفات الارتباط",
            "<p>نستخدم ملفات ارتباط ضرورية فقط.</p>",
            days(25)));
    cms.addPolicyPage(
        new PolicyPage(
            PolicyPageKey.COOKIE_POLICY,
            EN,
            "Cookie policy",
            "<p>We use essential cookies only.</p>",
            days(25)));
  }

  // ------------------------------------------------------------------ featured picks

  /**
   * U10 / A19: P1 order 2 published (J1); P2 order 1 published (J2); P3 draft (J3); P4 window ended
   * yesterday (J4); P5 window starts tomorrow (J5); P6 published duplicate of J1 (order 3).
   * Expected selection at {@link #T0}: [J2, J1].
   */
  public static List<FeaturedJobPick> picksP1toP6() {
    Instant yesterday = T0.minus(Duration.ofDays(1));
    Instant tomorrow = T0.plus(Duration.ofDays(1));
    return List.of(
        pick("p1", J1, 2, null, null, PublicationStatus.PUBLISHED),
        pick("p2", J2, 1, null, null, PublicationStatus.PUBLISHED),
        pick("p3", J3, 0, null, null, PublicationStatus.DRAFT),
        pick("p4", J4, 0, T0.minus(Duration.ofDays(10)), yesterday, PublicationStatus.PUBLISHED),
        pick("p5", J5, 0, tomorrow, null, PublicationStatus.PUBLISHED),
        pick("p6", J1, 3, null, null, PublicationStatus.PUBLISHED));
  }

  public static FeaturedJobPick pick(
      String ref,
      JobPostingId job,
      int order,
      Instant from,
      Instant until,
      PublicationStatus status) {
    return new FeaturedJobPick(new ContentRef(ref), job, order, from, until, status);
  }

  public static JobPostingId job(int n) {
    return new JobPostingId(UUID.fromString(String.format("00000000-0000-4000-b000-%012d", n)));
  }

  // ------------------------------------------------------------------ small helpers

  public static Audience all() {
    return audience(Set.of(AudienceRole.ALL), Set.of(), Set.of());
  }

  public static Audience audience(
      Set<AudienceRole> roles, Set<String> sectors, Set<String> governorates) {
    return new Audience(roles, sectors, governorates);
  }

  public static Instant days(int daysBeforeT0) {
    return T0.minus(Duration.ofDays(daysBeforeT0));
  }
}

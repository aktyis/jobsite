package org.jobsite.architecture.rules;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnitAccess;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaPackage;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * The class-level architecture rules of {@code Vault/Handover_Packages/00-Shared-Foundations.md}.
 *
 * <p>One method per rule, named after the rule ID: R01-R21 and R25 from §4, N01-N07 from §3
 * (naming), S34a/S34b from §3.4 (time), K01/K02 from §1.2 and §5 (kernel). Every rule is generic
 * over the modules of a {@link Scope}, so modules enabled later are covered without changes, and
 * every rule allows an empty subject set so the skeleton (no classes yet) passes.
 *
 * <p>R26 (staff-only contracts) was added by the human at G-W2 (questions.md §Q P3-BC05-ARCH-ROLE,
 * option A).
 *
 * <p>The migration rules R22/R23 scan files and live in {@link MigrationRules}. R24 needs a
 * migrated database and is not a static rule.
 */
public final class JobSiteRules {

  // Framework and annotation type names (by name, so fixtures and production share them).
  private static final String SPRING = "org.springframework";
  private static final String CONFIGURATION = SPRING + ".context.annotation.Configuration";
  private static final String SPRING_BOOT_APPLICATION =
      SPRING + ".boot.autoconfigure.SpringBootApplication";
  private static final String REST_CONTROLLER = SPRING + ".web.bind.annotation.RestController";
  private static final String REQUEST_MAPPING = SPRING + ".web.bind.annotation.RequestMapping";
  private static final String PRE_AUTHORIZE = SPRING + ".security.access.prepost.PreAuthorize";
  private static final String AUTOWIRED = SPRING + ".beans.factory.annotation.Autowired";
  private static final String VALUE = SPRING + ".beans.factory.annotation.Value";
  private static final String JAKARTA_INJECT = "jakarta.inject.Inject";
  private static final String JAVAX_INJECT = "javax.inject.Inject";
  private static final String ENTITY = "jakarta.persistence.Entity";
  private static final String TABLE = "jakarta.persistence.Table";

  /** R6: persistence technology packages. */
  private static final String[] PERSISTENCE_PACKAGES = {
    "jakarta.persistence..",
    "org.hibernate..",
    "org.springframework.data..",
    "org.springframework.jdbc..",
    "org.springframework.orm..",
    "org.flywaydb..",
    "java.sql..",
    "javax.sql.."
  };

  /** R18: personal-data component names (FND-Q13), compared case-insensitively. */
  static final Set<String> PII_DENYLIST =
      Set.of(
          "name",
          "firstname",
          "lastname",
          "fullname",
          "email",
          "emailaddress",
          "phone",
          "mobile",
          "mobilenumber",
          "address",
          "nationalid",
          "idnumber",
          "dateofbirth",
          "birthdate",
          "cvtext",
          "resumetext",
          "password");

  /** R25: simple names reserved for the kernel. */
  static final Set<String> KERNEL_ONLY_NAMES =
      Set.of(
          "UserAccountId",
          "Role",
          "Actor",
          "ActorType",
          "CurrentUser",
          "AuthenticatedUser",
          "Page",
          "CanonicalJobPosting",
          "CanonicalLocation");

  /** R25: simple names reserved for {@code jobseekerprofile.contracts.events}. */
  static final Set<String> SEEKER_PURGE_NAMES = Set.of("SeekerDataPurged", "PurgeContext");

  /** R26: module whose classes may call staff-only contracts (it checks the staff role). */
  static final String STAFF_CALLER_MODULE = "backoffice";

  /** §3.1: allowed sub-packages per layer. */
  static final Map<String, Set<String>> SUB_PACKAGES =
      Map.of(
          "domain", Set.of("model", "event", "service", "policy", "repository", "port"),
          "application", Set.of("command", "query", "subscriber", "process"),
          "infrastructure", Set.of("persistence", "messaging", "adapter", "config"),
          "api", Set.of("dto"),
          "contracts", Set.of("events", "api"));

  private final Scope s;

  public JobSiteRules(Scope scope) {
    this.s = scope;
  }

  public Scope scope() {
    return s;
  }

  /** Every class rule, keyed by rule ID, in Foundations order. */
  public Map<String, ArchRule> all() {
    Map<String, ArchRule> r = new LinkedHashMap<>();
    r.put("R01", r01DomainIsPure());
    r.put("R02", r02ApplicationIsFrameworkFree());
    r.put("R03", r03ContractsDependOnJdkAndKernelAllowList());
    r.put("R04", r04DependencyDirection());
    r.put("R05", r05NoDomainLeakThroughApi());
    r.put("R06", r06PersistenceOnlyInInfrastructure());
    r.put("R07", r07NoSpringInDomainOrContracts());
    r.put("R08", r08NoAmbientTimeOrRandomness());
    r.put("R09", r09ContractsOnlyCoupling());
    r.put("R10", r10WhereOtherContractsMayBeUsed());
    r.put("R11", r11HostIsOnlyCompositionRoot());
    r.put("R12", r12KernelDoesNotKnowModules());
    r.put("R13", r13NoPackageCycles());
    r.put("R14", r14ValueObjectsAndEventsAreRecords());
    r.put("R15", r15TypedIds());
    r.put("R16", r16IntegrationEventsWellFormed());
    r.put("R17", r17Controllers());
    r.put("R18", r18NoPersonalDataInEvents());
    r.put("R19", r19JpaMappingStaysInSchema());
    r.put("R20", r20NoFieldInjection());
    r.put("R21", r21HandlersLiveInApplication());
    r.put("R25", r25SharedTypesDefinedOnce());
    r.put("R26", r26StaffOnlyContractsOnlyFromBackOffice());
    r.put("N01", n01PackageStructure());
    r.put("N02", n02DomainEventsInDomainEvent());
    r.put("N03", n03HandlerNames());
    r.put("N04", n04CommandsAndQueriesAreRecords());
    r.put("N05", n05JpaEntityNames());
    r.put("N06", n06RestDtos());
    r.put("N07", n07Repositories());
    r.put("S34a", s34aNoLegacyOrZonedTimeTypes());
    r.put("S34b", s34bOnlyDomainServicesHoldAClockInDomain());
    r.put("K01", k01KernelIsJdkOnly());
    r.put("K02", k02NoProductionDependencyOnTestingFixtures());
    return r;
  }

  // ------------------------------------------------------------------ §4 layer rules

  /** R1: module domain depends only on java.., own domain, kernel domain and sharedkernel. */
  public ArchRule r01DomainIsPure() {
    return classes()
        .that(inLayer("domain"))
        .should(
            onlyDependOn(
                "java.., the own module's domain, buildingblocks.domain and"
                    + " buildingblocks.sharedkernel",
                (o, t) ->
                    isJava(t)
                        || (s.sameModule(o, t) && s.inLayer(t, "domain"))
                        || s.inKernel(t, "domain")
                        || s.inKernel(t, "sharedkernel")))
        .because("Foundations §4 R1: the domain is pure")
        .allowEmptyShould(true);
  }

  /** R2: module application depends only on JDK, own domain/application/contracts, kernel. */
  public ArchRule r02ApplicationIsFrameworkFree() {
    return classes()
        .that(inLayer("application"))
        .should(
            onlyDependOn(
                "java.., the own module's domain/application/contracts,"
                    + " buildingblocks.{domain,sharedkernel,contracts,application} and other"
                    + " modules' contracts.events",
                (o, t) ->
                    isJava(t)
                        || (s.sameModule(o, t)
                            && (s.inLayer(t, "domain")
                                || s.inLayer(t, "application")
                                || s.inLayer(t, "contracts")))
                        || s.inKernel(t, "domain")
                        || s.inKernel(t, "sharedkernel")
                        || s.inKernel(t, "contracts")
                        || s.inKernel(t, "application")
                        || (s.otherModule(o, t) && s.inLayer(t, "contracts", "events"))))
        .because("Foundations §4 R2 (FND-Q08): the application layer is framework-free")
        .allowEmptyShould(true);
  }

  /** R3 (amended, G-XQ-02): contracts depend on JDK, kernel contracts/sharedkernel, allow-list. */
  public ArchRule r03ContractsDependOnJdkAndKernelAllowList() {
    Set<String> allowList =
        Set.of(
            s.kernelType("domain", "Result"),
            s.kernelType("domain", "Result$Success"),
            s.kernelType("domain", "Result$Failure"),
            s.kernelType("domain", "Error"),
            s.kernelType("domain", "ErrorKind"));
    return classes()
        .that(inLayer("contracts"))
        .should(
            onlyDependOn(
                "java.., the own module's contracts, buildingblocks.contracts,"
                    + " buildingblocks.sharedkernel and exactly buildingblocks.domain."
                    + allowList.stream()
                        .map(n -> n.substring(n.lastIndexOf('.') + 1))
                        .sorted()
                        .toList(),
                (o, t) ->
                    isJava(t)
                        || (s.sameModule(o, t) && s.inLayer(t, "contracts"))
                        || s.inKernel(t, "contracts")
                        || s.inKernel(t, "sharedkernel")
                        || allowList.contains(t.getName())))
        .because("Foundations §4 R3 (amended 2026-11-30) and §2.2 rule 3")
        .allowEmptyShould(true);
  }

  /** R4: domain <- application <- infrastructure / api, inside one module. */
  public ArchRule r04DependencyDirection() {
    Map<String, Set<String>> forbidden =
        Map.of(
            "domain", Set.of("application", "infrastructure", "api"),
            "application", Set.of("infrastructure", "api"),
            "api", Set.of("infrastructure"),
            "infrastructure", Set.of("api"));
    return classes()
        .that(inAnyModule())
        .should(
            notDependOn(
                "a layer of the own module against the direction domain <- application <-"
                    + " infrastructure/api",
                (o, t) ->
                    s.sameModule(o, t)
                        && s.layerOf(o)
                            .map(lo -> forbidden.getOrDefault(lo, Set.of()))
                            .flatMap(f -> s.layerOf(t).map(f::contains))
                            .orElse(false)))
        .because("Foundations §4 R4")
        .allowEmptyShould(true);
  }

  /** R5: api never sees entities/aggregates, handlers, repositories or ports. */
  public ArchRule r05NoDomainLeakThroughApi() {
    String entity = s.kernelType("domain", "Entity");
    List<String> handlers =
        List.of(
            s.kernelType("application", "CommandHandler"),
            s.kernelType("application", "QueryHandler"),
            s.kernelType("application", "IntegrationEventHandler"));
    return classes()
        .that(inLayer("api"))
        .should(
            notDependOn(
                "Entity/AggregateRoot subclasses, handlers, domain.repository or domain.port"
                    + " (controllers go through CommandBus/QueryBus)",
                (o, t) ->
                    t.isAssignableTo(entity)
                        || handlers.stream().anyMatch(t::isAssignableTo)
                        || s.inLayer(t, "domain", "repository")
                        || s.inLayer(t, "domain", "port")))
        .because("Foundations §4 R5")
        .allowEmptyShould(true);
  }

  /** R6: persistence technology only in module infrastructure, kernel infrastructure, host. */
  public ArchRule r06PersistenceOnlyInInfrastructure() {
    return noClasses()
        .that(
            describe(
                "are not in a module's infrastructure, buildingblocks.infrastructure,"
                    + " buildingblocks.testing (test-only, §J Q-8) or host",
                c ->
                    !(s.inLayer(c, "infrastructure")
                        || s.inKernel(c, "infrastructure")
                        || s.inKernel(c, "testing")
                        || s.inHost(c))))
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(PERSISTENCE_PACKAGES)
        .because("Foundations §4 R6; buildingblocks.testing exempt (questions.md §J Q-8)")
        .allowEmptyShould(true);
  }

  /** R7: nothing in ..domain.. or ..contracts.. touches Spring or jakarta. */
  public ArchRule r07NoSpringInDomainOrContracts() {
    DescribedPredicate<JavaClass> springOrJakarta =
        describe(
            "a Spring or jakarta type",
            t -> Scope.isIn(t.getPackageName(), SPRING) || isInJakarta(t));
    return noClasses()
        .that()
        .resideInAnyPackage("..domain..", "..contracts..")
        .should()
        .dependOnClassesThat(springOrJakarta)
        .orShould()
        .beAnnotatedWith(
            describe(
                "a Spring or jakarta annotation",
                (JavaAnnotation<?> a) -> springOrJakarta.test(a.getRawType())))
        .because("Foundations §4 R7")
        .allowEmptyShould(true);
  }

  /** R8: no ambient time or randomness in ..domain.. and ..application... */
  public ArchRule r08NoAmbientTimeOrRandomness() {
    Set<String> legacyTypes =
        Set.of("java.util.Date", "java.util.Calendar", "java.time.LocalDateTime");
    return classes()
        .that()
        .resideInAnyPackage("..domain..", "..application..")
        .should(
            new ArchCondition<JavaClass>(
                "not call Instant/LocalDate/LocalDateTime/LocalTime/ZonedDateTime/OffsetDateTime"
                    + ".now() without a Clock, System.currentTimeMillis(), Clock.systemUTC(),"
                    + " Clock.systemDefaultZone(), UUID.randomUUID(), and not use Date, Calendar,"
                    + " LocalDateTime") {
              @Override
              public void check(JavaClass c, ConditionEvents events) {
                for (JavaAccess<?> a : c.getAccessesFromSelf()) {
                  if (a instanceof JavaCodeUnitAccess<?> call && isAmbient(call)) {
                    events.add(SimpleConditionEvent.violated(a, a.getDescription()));
                  }
                }
                for (Dependency d : c.getDirectDependenciesFromSelf()) {
                  if (legacyTypes.contains(d.getTargetClass().getBaseComponentType().getName())) {
                    events.add(SimpleConditionEvent.violated(d, d.getDescription()));
                  }
                }
              }
            })
        .because("Foundations §4 R8 and §3.4")
        .allowEmptyShould(true);
  }

  private static final Set<String> NOW_OWNERS =
      Set.of(
          "java.time.Instant",
          "java.time.LocalDate",
          "java.time.LocalDateTime",
          "java.time.LocalTime",
          "java.time.ZonedDateTime",
          "java.time.OffsetDateTime",
          "java.time.OffsetTime",
          "java.time.Year",
          "java.time.YearMonth");

  private static boolean isAmbient(JavaCodeUnitAccess<?> call) {
    String owner = call.getTargetOwner().getName();
    String name = call.getName();
    List<JavaClass> params = call.getTarget().getRawParameterTypes();
    if (NOW_OWNERS.contains(owner) && name.equals("now")) {
      // Only now(Clock) is allowed; now() and now(ZoneId) read the ambient clock.
      return !(params.size() == 1 && params.get(0).getName().equals("java.time.Clock"));
    }
    return (owner.equals("java.lang.System") && name.equals("currentTimeMillis"))
        || (owner.equals("java.time.Clock")
            && (name.equals("systemUTC") || name.equals("systemDefaultZone")))
        || (owner.equals("java.util.UUID") && name.equals("randomUUID"));
  }

  // ------------------------------------------------------------------ §4 module boundary rules

  /** R9: module A depends on module B only through B.contracts. */
  public ArchRule r09ContractsOnlyCoupling() {
    return classes()
        .that(inAnyModule())
        .should(
            notDependOn(
                "another module except through its contracts",
                (o, t) -> s.otherModule(o, t) && !s.inLayer(t, "contracts")))
        .because("Foundations §4 R9 and §2.2 rule 1")
        .allowEmptyShould(true);
  }

  /**
   * R10: other modules' contracts.api only from infrastructure.adapter (stricter §2.2 rule 2
   * reading), contracts.events only from application.{subscriber,process} and infrastructure;
   * domain never sees another module.
   */
  public ArchRule r10WhereOtherContractsMayBeUsed() {
    return classes()
        .that(inAnyModule())
        .should(
            notDependOn(
                "another module's contracts.api outside the own infrastructure.adapter, another"
                    + " module's contracts.events outside the own application.subscriber/process"
                    + " or infrastructure, any other package of another module's contracts, or"
                    + " (from the domain) another module at all",
                (o, t) -> {
                  if (!s.otherModule(o, t)) {
                    return false;
                  }
                  if (s.inLayer(o, "domain")) {
                    return true;
                  }
                  if (s.inLayer(t, "contracts", "api")) {
                    return !s.inLayer(o, "infrastructure", "adapter");
                  }
                  if (s.inLayer(t, "contracts", "events")) {
                    return !(s.inLayer(o, "application", "subscriber")
                        || s.inLayer(o, "application", "process")
                        || s.inLayer(o, "infrastructure"));
                  }
                  return true;
                }))
        .because("Foundations §4 R10 and §2.2 rule 2")
        .allowEmptyShould(true);
  }

  /** R11: host is the only composition root. */
  public ArchRule r11HostIsOnlyCompositionRoot() {
    return classes()
        .should(
            new ArchCondition<JavaClass>(
                "be @SpringBootApplication / declare main only in host, be @Configuration only in"
                    + " infrastructure, api, buildingblocks.infrastructure or host, and not depend"
                    + " on host unless in host") {
              @Override
              public void check(JavaClass c, ConditionEvents events) {
                if (s.inHost(c) || s.inKernel(c, "testing")) {
                  return; // host; buildingblocks.testing is exempt (questions.md §J Q-8)
                }
                if (annotatedOrMeta(c, SPRING_BOOT_APPLICATION)) {
                  violated(events, c, c.getName() + " is @SpringBootApplication outside host");
                }
                if (hasMainMethod(c)) {
                  violated(events, c, c.getName() + " declares main(String[]) outside host");
                }
                boolean configAllowed =
                    s.inLayer(c, "infrastructure")
                        || s.inLayer(c, "api")
                        || s.inKernel(c, "infrastructure");
                if (!configAllowed && annotatedOrMeta(c, CONFIGURATION)) {
                  violated(
                      events,
                      c,
                      c.getName()
                          + " is (meta-)annotated @Configuration outside infrastructure/api/"
                          + "buildingblocks.infrastructure/host");
                }
                for (Dependency d : c.getDirectDependenciesFromSelf()) {
                  if (s.inHost(d.getTargetClass().getBaseComponentType())) {
                    events.add(SimpleConditionEvent.violated(d, d.getDescription()));
                  }
                }
              }
            })
        .because("Foundations §4 R11; buildingblocks.testing exempt (questions.md §J Q-8)")
        .allowEmptyShould(true);
  }

  /** R12: the kernel never depends on a module. */
  public ArchRule r12KernelDoesNotKnowModules() {
    return classes()
        .that(describe("are in the shared kernel", s::inKernel))
        .should(notDependOn("any module package", (o, t) -> s.inModule(t)))
        .because("Foundations §4 R12")
        .allowEmptyShould(true);
  }

  /**
   * R13: no cycles between the sub-packages of a module (one slice per module + sub-package path,
   * kernel and host likewise). Human decision (questions.md §J Q-2): {@code domain.model..} and
   * {@code domain.event..} of one module form a single slice, so a cycle between exactly those two
   * is allowed; every other cycle (also one passing through domain.event) still fails. Cross-module
   * cycles at module level are legal by design (§2.2 rule 3) and are not checked.
   */
  public ArchRule r13NoPackageCycles() {
    return SlicesRuleDefinition.slices()
        .assignedFrom(
            new SliceAssignment() {
              @Override
              public SliceIdentifier getIdentifierOf(JavaClass c) {
                String pkg = c.getPackageName();
                if (!pkg.startsWith(s.moduleRoot() + ".")) {
                  return SliceIdentifier.ignore();
                }
                List<String> parts =
                    List.of(pkg.substring(s.moduleRoot().length() + 1).split("\\.", -1));
                if (parts.size() < 2) {
                  return SliceIdentifier.ignore();
                }
                String unit = parts.get(0);
                if (s.inModule(c)
                    && parts.size() >= 3
                    && parts.get(1).equals("domain")
                    && (parts.get(2).equals("model") || parts.get(2).equals("event"))) {
                  return SliceIdentifier.of(unit, "domain.model+event");
                }
                return SliceIdentifier.of(unit, String.join(".", parts.subList(1, parts.size())));
              }

              @Override
              public String getDescription() {
                return "sub-packages of "
                    + s.moduleRoot()
                    + ".<unit> (domain.model and domain.event of a module form one slice)";
              }
            })
        .should()
        .beFreeOfCycles()
        .because("Foundations §4 R13; domain.model <-> domain.event allowed (questions.md §J Q-2)")
        .allowEmptyShould(true);
  }

  // ------------------------------------------------------------------ §4 shape rules

  /** R14: ValueObject (record or enum), DomainEvent and IntegrationEvent (record). */
  public ArchRule r14ValueObjectsAndEventsAreRecords() {
    String vo = s.kernelType("domain", "ValueObject");
    String de = s.kernelType("domain", "DomainEvent");
    String ie = s.kernelType("contracts", "IntegrationEvent");
    return classes()
        .that(
            describe(
                "are concrete implementations of ValueObject, DomainEvent or IntegrationEvent",
                c ->
                    !c.isInterface()
                        && (c.isAssignableTo(vo) || c.isAssignableTo(de) || c.isAssignableTo(ie))))
        .should(
            check(
                "be records (ValueObject: record or enum)",
                c -> {
                  boolean event = c.isAssignableTo(de) || c.isAssignableTo(ie);
                  if (isRecord(c)) {
                    return Optional.empty();
                  }
                  if (!event && isEnumOrEnumConstant(c)) {
                    return Optional.empty();
                  }
                  return Optional.of(
                      c.getName()
                          + (event
                              ? " is an event but not a record"
                              : " is a value object but" + " neither a record nor an enum"));
                }))
        .because("Foundations §4 R14 and §3.2")
        .allowEmptyShould(true);
  }

  /** R15: TypedId implementations are records {@code <Name>Id(UUID value)}. */
  public ArchRule r15TypedIds() {
    String typedId = s.kernelType("domain", "TypedId");
    return classes()
        .that(
            describe(
                "are concrete TypedId implementations",
                c -> !c.isInterface() && c.isAssignableTo(typedId)))
        .should(
            check(
                "be a record named <Name>Id with exactly one component UUID value",
                c -> {
                  List<JavaField> fields = instanceFields(c);
                  boolean ok =
                      isRecord(c)
                          && c.getSimpleName().endsWith("Id")
                          && fields.size() == 1
                          && fields.get(0).getName().equals("value")
                          && fields.get(0).getRawType().getName().equals("java.util.UUID");
                  return ok
                      ? Optional.empty()
                      : Optional.of(
                          c.getName()
                              + " is not a record <Name>Id(UUID value); components: "
                              + fields.stream()
                                  .map(f -> f.getRawType().getSimpleName() + " " + f.getName())
                                  .toList());
                }))
        .because("Foundations §4 R15 and §3.2")
        .allowEmptyShould(true);
  }

  /**
   * R16: IntegrationEvents are annotated, live in contracts.events, carry a unique name equal to
   * the class name; every other top-level type in contracts.events is a supporting record/enum used
   * by an event of that package.
   */
  public ArchRule r16IntegrationEventsWellFormed() {
    String ie = s.kernelType("contracts", "IntegrationEvent");
    String annotation = s.kernelType("contracts", "IntegrationEventType");
    return classes()
        .that(
            describe(
                "implement IntegrationEvent or are top-level types in a module's contracts.events",
                c ->
                    (!c.isInterface() && c.isAssignableTo(ie))
                        || (c.isTopLevelClass() && s.inLayer(c, "contracts", "events"))))
        .should(
            new ArchCondition<JavaClass>(
                "be annotated @IntegrationEventType with a unique name equal to the simple class"
                    + " name, reside in contracts.events, or be a supporting record/enum used by"
                    + " an event") {
              private final Map<String, Set<String>> classesByName = new TreeMap<>();

              @Override
              public void init(Collection<JavaClass> all) {
                classesByName.clear();
              }

              @Override
              public void check(JavaClass c, ConditionEvents events) {
                boolean isEvent = !c.isInterface() && c.isAssignableTo(ie);
                if (!isEvent) {
                  if (!(isRecord(c) || c.isEnum())) {
                    violated(
                        events, c, c.getName() + " in contracts.events is neither record nor enum");
                  } else if (!isUsedByAnEventOfItsPackage(c, ie)) {
                    violated(
                        events,
                        c,
                        c.getName()
                            + " is a top-level type in contracts.events that is no IntegrationEvent"
                            + " and is not used by any event of the package");
                  }
                  return;
                }
                if (!s.inLayer(c, "contracts", "events")) {
                  violated(
                      events,
                      c,
                      c.getName()
                          + " implements IntegrationEvent outside"
                          + " <module>.contracts.events");
                }
                Optional<? extends JavaAnnotation<?>> ann = c.tryGetAnnotationOfType(annotation);
                if (ann.isEmpty()) {
                  violated(events, c, c.getName() + " is not annotated @IntegrationEventType");
                  return;
                }
                String name = ann.get().get("name").map(Object::toString).orElse("");
                classesByName.computeIfAbsent(name, k -> new TreeSet<>()).add(c.getName());
                if (!name.equals(c.getSimpleName())) {
                  violated(
                      events,
                      c,
                      c.getName()
                          + " has @IntegrationEventType(name = \""
                          + name
                          + "\") but the record name must equal the Event Map name (§3.2)");
                }
              }

              @Override
              public void finish(ConditionEvents events) {
                classesByName.forEach((name, owners) -> {
                  if (owners.size() > 1) {
                    events.add(
                        SimpleConditionEvent.violated(
                            name,
                            "@IntegrationEventType name \""
                                + name
                                + "\" is not unique: "
                                + owners));
                  }
                });
              }
            })
        .because("Foundations §4 R16, §3.2, §3.8")
        .allowEmptyShould(true);
  }

  private boolean isUsedByAnEventOfItsPackage(JavaClass candidate, String ie) {
    JavaPackage events = candidate.getPackage();
    while (events.getParent().isPresent() && !events.getName().endsWith(".contracts.events")) {
      events = events.getParent().get();
    }
    for (JavaClass e : events.getClassesInPackageTree()) {
      if (!e.isInterface() && e.isAssignableTo(ie) && reachableTypes(e).contains(candidate)) {
        return true;
      }
    }
    return false;
  }

  /** Types reachable from a class through instance field types and their type arguments. */
  private static Set<JavaClass> reachableTypes(JavaClass root) {
    Set<JavaClass> seen = new HashSet<>();
    Deque<JavaClass> todo = new ArrayDeque<>(List.of(root));
    while (!todo.isEmpty()) {
      JavaClass c = todo.pop();
      for (JavaField f : instanceFields(c)) {
        for (JavaClass t : f.getType().getAllInvolvedRawTypes()) {
          JavaClass base = t.getBaseComponentType();
          if (!base.isPrimitive() && !isJava(base) && seen.add(base)) {
            todo.push(base);
          }
        }
      }
    }
    return seen;
  }

  /** R17: controllers live in api, map /api/v1/, and every handler method is secured. */
  public ArchRule r17Controllers() {
    String publicEndpoint = s.kernelType("infrastructure", "PublicEndpoint");
    return classes()
        .that(describe("are @RestController", c -> annotatedOrMeta(c, REST_CONTROLLER)))
        .should(
            new ArchCondition<JavaClass>(
                "reside in a module's api layer, have a class-level @RequestMapping under"
                    + " /api/v1/ and annotate every public handler method with @PreAuthorize or"
                    + " @PublicEndpoint") {
              @Override
              public void check(JavaClass c, ConditionEvents events) {
                if (!s.inLayer(c, "api")) {
                  violated(events, c, c.getName() + " is a @RestController outside <module>.api");
                }
                Optional<? extends JavaAnnotation<?>> mapping =
                    c.tryGetAnnotationOfType(REQUEST_MAPPING);
                List<String> paths = mapping.map(JobSiteRules::mappingPaths).orElse(List.of());
                if (paths.isEmpty()) {
                  violated(
                      events,
                      c,
                      c.getName() + " has no class-level @RequestMapping path (must be /api/v1/…)");
                }
                for (String p : paths) {
                  if (!p.startsWith("/api/v1/")) {
                    violated(
                        events,
                        c,
                        c.getName() + " maps \"" + p + "\", which does not start with /api/v1/");
                  }
                }
                for (JavaMethod m : c.getMethods()) {
                  boolean handler =
                      m.getModifiers().contains(JavaModifier.PUBLIC)
                          && (m.isAnnotatedWith(REQUEST_MAPPING)
                              || m.isMetaAnnotatedWith(REQUEST_MAPPING));
                  if (handler
                      && !(m.isAnnotatedWith(PRE_AUTHORIZE) || m.isAnnotatedWith(publicEndpoint))) {
                    violated(
                        events,
                        m,
                        m.getFullName()
                            + " is a handler method without @PreAuthorize or"
                            + " @PublicEndpoint");
                  }
                }
              }
            })
        .because("Foundations §4 R17 and §3.6")
        .allowEmptyShould(true);
  }

  private static List<String> mappingPaths(JavaAnnotation<?> mapping) {
    List<String> result = new ArrayList<>();
    for (String property : List.of("value", "path")) {
      mapping
          .get(property)
          .ifPresent(v -> {
            if (v instanceof Object[] array) {
              for (Object o : array) {
                result.add(String.valueOf(o));
              }
            } else {
              result.add(String.valueOf(v));
            }
          });
    }
    return result;
  }

  /** R18: no record component of an IntegrationEvent (recursively) has a personal-data name. */
  public ArchRule r18NoPersonalDataInEvents() {
    String ie = s.kernelType("contracts", "IntegrationEvent");
    return classes()
        .that(
            describe(
                "are concrete IntegrationEvents", c -> !c.isInterface() && c.isAssignableTo(ie)))
        .should(
            new ArchCondition<JavaClass>(
                "have no (nested) record component named " + new TreeSet<>(PII_DENYLIST)) {
              @Override
              public void check(JavaClass event, ConditionEvents events) {
                walk(event, event.getSimpleName(), new HashSet<>(), events, event);
              }

              private void walk(
                  JavaClass type,
                  String path,
                  Set<JavaClass> seen,
                  ConditionEvents events,
                  JavaClass event) {
                if (!seen.add(type)) {
                  return;
                }
                for (JavaField f : instanceFields(type)) {
                  String fieldPath = path + "." + f.getName();
                  if (PII_DENYLIST.contains(f.getName().toLowerCase(Locale.ROOT))) {
                    violated(
                        events,
                        event,
                        event.getName() + " carries personal data component " + fieldPath);
                  }
                  for (JavaClass t : f.getType().getAllInvolvedRawTypes()) {
                    JavaClass base = t.getBaseComponentType();
                    if (isRecord(base)) {
                      walk(base, fieldPath, seen, events, event);
                    }
                  }
                }
              }
            })
        .because("Foundations §4 R18, §3.8 (FND-Q13)")
        .allowEmptyShould(true);
  }

  /** R19: @Entity only in infrastructure.persistence with @Table(schema = own schema). */
  public ArchRule r19JpaMappingStaysInSchema() {
    return classes()
        .that(describe("are JPA @Entity classes", c -> c.isAnnotatedWith(ENTITY)))
        .should(
            check(
                "reside in <module>.infrastructure.persistence and carry @Table(schema = <module"
                    + " schema>)",
                c -> {
                  if (!s.inLayer(c, "infrastructure", "persistence")) {
                    return Optional.of(
                        c.getName() + " is an @Entity outside <module>.infrastructure.persistence");
                  }
                  String expected = s.moduleOf(c).flatMap(s::schemaOf).orElse("<unknown module>");
                  String actual =
                      c.tryGetAnnotationOfType(TABLE)
                          .flatMap(t -> t.get("schema"))
                          .map(Object::toString)
                          .orElse("");
                  return actual.equals(expected)
                      ? Optional.empty()
                      : Optional.of(
                          c.getName()
                              + " has @Table(schema = \""
                              + actual
                              + "\"), expected \""
                              + expected
                              + "\"");
                }))
        .because("Foundations §4 R19, §3.5, §6.4")
        .allowEmptyShould(true);
  }

  /** R20: constructor injection only (no injection annotations on fields or methods). */
  public ArchRule r20NoFieldInjection() {
    List<String> injection = List.of(AUTOWIRED, JAKARTA_INJECT, JAVAX_INJECT);
    return classes()
        .should(
            new ArchCondition<JavaClass>(
                "have no field annotated @Autowired/@Inject/@Value and no method annotated"
                    + " @Autowired/@Inject") {
              @Override
              public void check(JavaClass c, ConditionEvents events) {
                for (JavaField f : c.getFields()) {
                  for (String a : List.of(AUTOWIRED, JAKARTA_INJECT, JAVAX_INJECT, VALUE)) {
                    if (f.isAnnotatedWith(a)) {
                      violated(events, f, f.getFullName() + " is annotated @" + simple(a));
                    }
                  }
                }
                for (JavaMethod m : c.getMethods()) {
                  for (String a : injection) {
                    if (m.isAnnotatedWith(a)) {
                      violated(events, m, m.getFullName() + " is annotated @" + simple(a));
                    }
                  }
                }
              }
            })
        .because("Foundations §4 R20")
        .allowEmptyShould(true);
  }

  /** R21: handler implementations live in application (or the kernel). */
  public ArchRule r21HandlersLiveInApplication() {
    List<String> handlers =
        List.of(
            s.kernelType("application", "CommandHandler"),
            s.kernelType("application", "QueryHandler"),
            s.kernelType("application", "IntegrationEventHandler"));
    return classes()
        .that(
            describe(
                "implement CommandHandler, QueryHandler or IntegrationEventHandler",
                c -> !c.isInterface() && handlers.stream().anyMatch(c::isAssignableTo)))
        .should(
            check(
                "reside in a module's application layer or in the kernel",
                c ->
                    s.inLayer(c, "application") || s.inKernel(c)
                        ? Optional.empty()
                        : Optional.of(c.getName() + " is a handler outside <module>.application")))
        .because("Foundations §4 R21")
        .allowEmptyShould(true);
  }

  /** R25: kernel and shared records are defined once; contracts has only events and api. */
  public ArchRule r25SharedTypesDefinedOnce() {
    String purgeHome = s.moduleRoot() + ".jobseekerprofile.contracts.events";
    return classes()
        .should(
            check(
                "not redefine "
                    + new TreeSet<>(KERNEL_ONLY_NAMES)
                    + " outside the kernel, "
                    + new TreeSet<>(SEEKER_PURGE_NAMES)
                    + " outside jobseekerprofile.contracts.events, nor use contracts packages"
                    + " other than contracts.events / contracts.api",
                c -> {
                  String simple = c.getSimpleName();
                  if (KERNEL_ONLY_NAMES.contains(simple) && !s.inKernel(c)) {
                    return Optional.of(c.getName() + " redefines kernel type " + simple);
                  }
                  if (SEEKER_PURGE_NAMES.contains(simple)
                      && !c.getPackageName().equals(purgeHome)) {
                    return Optional.of(
                        c.getName()
                            + " redefines "
                            + simple
                            + " (defined once in "
                            + purgeHome
                            + ")");
                  }
                  if (s.inLayer(c, "contracts")
                      && !(s.inLayer(c, "contracts", "events")
                          || s.inLayer(c, "contracts", "api"))) {
                    return Optional.of(
                        c.getName()
                            + " is in contracts package "
                            + c.getPackageName()
                            + " (only contracts.events and contracts.api exist)");
                  }
                  return Optional.empty();
                }))
        .because("Foundations §4 R25")
        .allowEmptyShould(true);
  }

  /**
   * R26: a {@code @StaffOnly} type (kernel {@code buildingblocks.contracts.StaffOnly}) is used only
   * by the back-office module, which checks the staff role before it calls, by the module that owns
   * the type, and by the host composition root (package BC-05 App. C.3; questions.md §Q
   * P3-BC05-ARCH-ROLE).
   */
  public ArchRule r26StaffOnlyContractsOnlyFromBackOffice() {
    String staffOnly = s.kernelType("contracts", "StaffOnly");
    return classes()
        .that(describe("are outside the host", c -> !s.inHost(c)))
        .should(
            new ArchCondition<JavaClass>(
                "not depend on a @StaffOnly type unless in module "
                    + STAFF_CALLER_MODULE
                    + " or the module that owns the type") {
              @Override
              public void check(JavaClass o, ConditionEvents events) {
                for (Dependency d : o.getDirectDependenciesFromSelf()) {
                  JavaClass t = d.getTargetClass().getBaseComponentType();
                  if (t.isPrimitive()
                      || !t.isAnnotatedWith(staffOnly)
                      || s.sameModule(o, t)
                      || s.moduleOf(o).filter(STAFF_CALLER_MODULE::equals).isPresent()) {
                    continue;
                  }
                  violated(
                      events,
                      d,
                      o.getName()
                          + " depends on @StaffOnly type "
                          + t.getName()
                          + " outside module "
                          + STAFF_CALLER_MODULE
                          + ": "
                          + d.getDescription());
                }
              }
            })
        .because("BC-05 package App. C.3: the back-office module checks the staff role")
        .allowEmptyShould(true);
  }

  // ------------------------------------------------------------------ §3 naming rules

  /** N01: module packages follow §3.1 exactly. */
  public ArchRule n01PackageStructure() {
    return classes()
        .that(inAnyModule())
        .should(
            check(
                "reside in <module>.<layer>[.<sub-package>..] with the layers and sub-packages of"
                    + " §3.1 "
                    + new TreeMap<>(SUB_PACKAGES),
                c -> {
                  Optional<String> layer = s.layerOf(c);
                  if (layer.isEmpty() || !SUB_PACKAGES.containsKey(layer.get())) {
                    return Optional.of(
                        c.getName() + " is not in one of the layers " + SUB_PACKAGES.keySet());
                  }
                  Optional<String> sub = s.subPackageOf(c);
                  if (sub.isPresent() && !SUB_PACKAGES.get(layer.get()).contains(sub.get())) {
                    return Optional.of(
                        c.getName()
                            + " is in sub-package "
                            + layer.get()
                            + "."
                            + sub.get()
                            + ", allowed: "
                            + new TreeSet<>(SUB_PACKAGES.get(layer.get())));
                  }
                  if (sub.isEmpty() && layer.get().equals("contracts")) {
                    return Optional.of(c.getName() + " sits directly in contracts");
                  }
                  return Optional.empty();
                }))
        .because("Foundations §3.1 (packages MUST NOT deviate)")
        .allowEmptyShould(true);
  }

  /** N02: module domain events live in domain.event. */
  public ArchRule n02DomainEventsInDomainEvent() {
    String de = s.kernelType("domain", "DomainEvent");
    return classes()
        .that(
            describe(
                "are module DomainEvent implementations",
                c -> s.inModule(c) && !c.isInterface() && c.isAssignableTo(de)))
        .should(
            check(
                "reside in <module>.domain.event",
                c ->
                    s.inLayer(c, "domain", "event")
                        ? Optional.empty()
                        : Optional.of(c.getName() + " is a domain event outside domain.event")))
        .because("Foundations §3.2")
        .allowEmptyShould(true);
  }

  /** N03: {@code <Command>Handler}, {@code <Query>Handler}, {@code On<Event>}. */
  public ArchRule n03HandlerNames() {
    String ch = s.kernelType("application", "CommandHandler");
    String qh = s.kernelType("application", "QueryHandler");
    String eh = s.kernelType("application", "IntegrationEventHandler");
    return classes()
        .that(
            describe(
                "are concrete module handlers",
                c ->
                    s.inModule(c)
                        && !c.isInterface()
                        && !c.getModifiers().contains(JavaModifier.ABSTRACT)
                        && (c.isAssignableTo(ch) || c.isAssignableTo(qh) || c.isAssignableTo(eh))))
        .should(
            check(
                "be named <Command>Handler / <Query>Handler / On<Event>",
                c -> {
                  String n = c.getSimpleName();
                  if ((c.isAssignableTo(ch) || c.isAssignableTo(qh)) && !n.endsWith("Handler")) {
                    return Optional.of(c.getName() + " must be named <Command|Query>Handler");
                  }
                  if (c.isAssignableTo(eh) && !(n.startsWith("On") && n.length() > 2)) {
                    return Optional.of(c.getName() + " must be named On<EventName>");
                  }
                  return Optional.empty();
                }))
        .because("Foundations §3.2")
        .allowEmptyShould(true);
  }

  /** N04: commands and queries are records. */
  public ArchRule n04CommandsAndQueriesAreRecords() {
    String cmd = s.kernelType("application", "Command");
    String qry = s.kernelType("application", "Query");
    return classes()
        .that(
            describe(
                "are concrete Command or Query implementations",
                c -> !c.isInterface() && (c.isAssignableTo(cmd) || c.isAssignableTo(qry))))
        .should(
            check(
                "be records",
                c ->
                    isRecord(c)
                        ? Optional.empty()
                        : Optional.of(c.getName() + " is a command/query but not a record")))
        .because("Foundations §3.2")
        .allowEmptyShould(true);
  }

  /** N05: {@code <Aggregate>JpaEntity} with {@code @Entity(name = "<Pkg><Aggregate>")}. */
  public ArchRule n05JpaEntityNames() {
    return classes()
        .that(
            describe(
                "are module JPA @Entity classes", c -> s.inModule(c) && c.isAnnotatedWith(ENTITY)))
        .should(
            check(
                "be named <Name>JpaEntity with @Entity(name = \"<Pkg><Aggregate>\")",
                c -> {
                  String module = s.moduleOf(c).orElseThrow();
                  if (!c.getSimpleName().endsWith("JpaEntity")) {
                    return Optional.of(c.getName() + " must be named <Name>JpaEntity");
                  }
                  String name =
                      c.tryGetAnnotationOfType(ENTITY)
                          .flatMap(a -> a.get("name"))
                          .map(Object::toString)
                          .orElse("");
                  boolean ok =
                      name.toLowerCase(Locale.ROOT).startsWith(module)
                          && name.length() > module.length()
                          && Character.isUpperCase(name.charAt(0));
                  return ok
                      ? Optional.empty()
                      : Optional.of(
                          c.getName()
                              + " has @Entity(name = \""
                              + name
                              + "\"); expected \"<Pkg><Aggregate>\" for module "
                              + module);
                }))
        .because("Foundations §3.2 (unique JPA entity names)")
        .allowEmptyShould(true);
  }

  /** N06: api.dto holds {@code <Name>Request} / {@code <Name>Response} records. */
  public ArchRule n06RestDtos() {
    return classes()
        .that(
            describe(
                "are top-level types in a module's api.dto",
                c -> c.isTopLevelClass() && s.inLayer(c, "api", "dto")))
        .should(
            check(
                "be records named <Name>Request or <Name>Response",
                c ->
                    isRecord(c)
                            && (c.getSimpleName().endsWith("Request")
                                || c.getSimpleName().endsWith("Response"))
                        ? Optional.empty()
                        : Optional.of(
                            c.getName() + " in api.dto is not a <Name>Request/Response record")))
        .because("Foundations §3.2")
        .allowEmptyShould(true);
  }

  /** N07: repositories are interfaces in domain.repository. */
  public ArchRule n07Repositories() {
    return classes()
        .that(
            describe(
                "are in a module's domain and named *Repository or reside in domain.repository",
                c ->
                    s.inLayer(c, "domain")
                        && c.isTopLevelClass()
                        && (c.getSimpleName().endsWith("Repository")
                            || s.inLayer(c, "domain", "repository"))))
        .should(
            check(
                "be interfaces named <Aggregate>Repository in <module>.domain.repository",
                c ->
                    c.isInterface()
                            && c.getSimpleName().endsWith("Repository")
                            && s.inLayer(c, "domain", "repository")
                        ? Optional.empty()
                        : Optional.of(
                            c.getName()
                                + " must be an interface <Aggregate>Repository in"
                                + " domain.repository")))
        .because("Foundations §3.2 (TD §17)")
        .allowEmptyShould(true);
  }

  // ------------------------------------------------------------------ §3.4 time

  /** S34a: Date, Calendar, LocalDateTime, ZonedDateTime never in domain, application, contracts. */
  public ArchRule s34aNoLegacyOrZonedTimeTypes() {
    return noClasses()
        .that()
        .resideInAnyPackage("..domain..", "..application..", "..contracts..")
        .should()
        .dependOnClassesThat()
        .haveFullyQualifiedName("java.util.Date")
        .orShould()
        .dependOnClassesThat()
        .haveFullyQualifiedName("java.util.Calendar")
        .orShould()
        .dependOnClassesThat()
        .haveFullyQualifiedName("java.time.LocalDateTime")
        .orShould()
        .dependOnClassesThat()
        .haveFullyQualifiedName("java.time.ZonedDateTime")
        .because("Foundations §3.4")
        .allowEmptyShould(true);
  }

  /** S34b: inside a module's domain only domain services hold a Clock. */
  public ArchRule s34bOnlyDomainServicesHoldAClockInDomain() {
    return classes()
        .that(
            describe(
                "are in a module's domain outside domain.service",
                c -> s.inLayer(c, "domain") && !s.inLayer(c, "domain", "service")))
        .should(
            check(
                "not hold a java.time.Clock field (aggregates receive Instant now)",
                c ->
                    c.getFields().stream()
                        .filter(f -> f.getRawType().getName().equals("java.time.Clock"))
                        .findFirst()
                        .map(f -> f.getFullName() + " holds a Clock outside domain.service")))
        .because("Foundations §3.4")
        .allowEmptyShould(true);
  }

  // ------------------------------------------------------------------ kernel (§1.2, §5)

  /** K01: kernel domain/sharedkernel/contracts/application are JDK-only. */
  public ArchRule k01KernelIsJdkOnly() {
    Set<String> base = Set.of("domain", "sharedkernel", "contracts");
    return classes()
        .that(
            describe(
                "are in buildingblocks.{domain,sharedkernel,contracts,application}",
                c -> base.stream().anyMatch(p -> s.inKernel(c, p)) || s.inKernel(c, "application")))
        .should(
            onlyDependOn(
                "java.. and buildingblocks.{domain,sharedkernel,contracts} (application: also"
                    + " buildingblocks.application)",
                (o, t) ->
                    isJava(t)
                        || base.stream().anyMatch(p -> s.inKernel(t, p))
                        || (s.inKernel(o, "application") && s.inKernel(t, "application"))))
        .because("Foundations §5.1-§5.5, §5.7 (JDK only) and §1.2")
        .allowEmptyShould(true);
  }

  /** K02: production code (modules, kernel) never depends on buildingblocks.testing. */
  public ArchRule k02NoProductionDependencyOnTestingFixtures() {
    return classes()
        .that(
            describe(
                "are module or kernel classes outside buildingblocks.testing",
                c -> s.inModule(c) || (s.inKernel(c) && !s.inKernel(c, "testing"))))
        .should(notDependOn("buildingblocks.testing", (o, t) -> s.inKernel(t, "testing")))
        .because("Foundations §1.2 (building-blocks-* except -testing)")
        .allowEmptyShould(true);
  }

  // ------------------------------------------------------------------ helpers

  private DescribedPredicate<JavaClass> inLayer(String layer) {
    return describe("are in a module's " + layer + " layer", c -> s.inLayer(c, layer));
  }

  private DescribedPredicate<JavaClass> inAnyModule() {
    return describe("are in a module", s::inModule);
  }

  private static <T> DescribedPredicate<T> describe(String description, Predicate<T> p) {
    return DescribedPredicate.describe(description, p);
  }

  static boolean isJava(JavaClass c) {
    return Scope.isIn(c.getPackageName(), "java");
  }

  private static boolean isInJakarta(JavaClass c) {
    return Scope.isIn(c.getPackageName(), "jakarta");
  }

  static boolean isRecord(JavaClass c) {
    return c.getRawSuperclass().map(sc -> sc.getName().equals("java.lang.Record")).orElse(false);
  }

  private static boolean isEnumOrEnumConstant(JavaClass c) {
    return c.isEnum() || c.getRawSuperclass().map(JavaClass::isEnum).orElse(false);
  }

  static List<JavaField> instanceFields(JavaClass c) {
    return c.getFields().stream()
        .filter(f -> !f.getModifiers().contains(JavaModifier.STATIC))
        .filter(f -> !f.getModifiers().contains(JavaModifier.SYNTHETIC))
        .toList();
  }

  private static boolean annotatedOrMeta(JavaClass c, String annotation) {
    return c.isAnnotatedWith(annotation) || c.isMetaAnnotatedWith(annotation);
  }

  private static boolean hasMainMethod(JavaClass c) {
    return c.getMethods().stream()
        .anyMatch(m ->
            m.getName().equals("main")
                && m.getModifiers().contains(JavaModifier.PUBLIC)
                && m.getModifiers().contains(JavaModifier.STATIC)
                && m.getRawParameterTypes().size() == 1
                && m.getRawParameterTypes().get(0).getName().equals("[Ljava.lang.String;"));
  }

  private static String simple(String fqn) {
    return fqn.substring(fqn.lastIndexOf('.') + 1);
  }

  private static void violated(ConditionEvents events, Object item, String message) {
    events.add(SimpleConditionEvent.violated(item, message));
  }

  /** Condition: every direct dependency target satisfies {@code allowed(origin, target)}. */
  private static ArchCondition<JavaClass> onlyDependOn(
      String description, BiPredicate<JavaClass, JavaClass> allowed) {
    return new ArchCondition<>("only depend on " + description) {
      @Override
      public void check(JavaClass origin, ConditionEvents events) {
        for (Dependency d : origin.getDirectDependenciesFromSelf()) {
          JavaClass t = d.getTargetClass().getBaseComponentType();
          if (!t.isPrimitive() && !allowed.test(origin, t)) {
            events.add(SimpleConditionEvent.violated(d, d.getDescription()));
          }
        }
      }
    };
  }

  /** Condition: no direct dependency target satisfies {@code forbidden(origin, target)}. */
  private static ArchCondition<JavaClass> notDependOn(
      String description, BiPredicate<JavaClass, JavaClass> forbidden) {
    return new ArchCondition<>("not depend on " + description) {
      @Override
      public void check(JavaClass origin, ConditionEvents events) {
        for (Dependency d : origin.getDirectDependenciesFromSelf()) {
          JavaClass t = d.getTargetClass().getBaseComponentType();
          if (!t.isPrimitive() && forbidden.test(origin, t)) {
            events.add(SimpleConditionEvent.violated(d, d.getDescription()));
          }
        }
      }
    };
  }

  /** Condition from a check that returns a violation message or empty. */
  private static ArchCondition<JavaClass> check(
      String description, java.util.function.Function<JavaClass, Optional<String>> check) {
    return new ArchCondition<>(description) {
      @Override
      public void check(JavaClass c, ConditionEvents events) {
        check.apply(c).ifPresent(msg -> events.add(SimpleConditionEvent.violated(c, msg)));
      }
    };
  }
}

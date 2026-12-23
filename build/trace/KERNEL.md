# Trace matrix — shared kernel (KERNEL), Phase 1 step 1.3

| Field | Value |
|---|---|
| Source | `Vault/Handover_Packages/00-Shared-Foundations.md` §5, §6.1–§6.3, §9 (K-01 … K-73), §4 R24 (questions.md §J P1-ARCH-Q6), §5.9 fixtures; decisions questions.md §K |
| Tests | `tests/kernel` (Gradle `:tests-kernel`): `src/test/java` = no DB (`gate.sh unit`), `src/integrationTest/java` = Testcontainers PostgreSQL (`gate.sh integration`); the two source sets are independent |
| Author | test-designer, 2026-11-30; revised 2026-12-01 after test-auditor review `build/reviews/P1.kernel.tests.md` (B1, S1–S6, S9, S10, N1–N6) |
| Status | RED by compilation in both source sets (building-blocks has no classes yet; step 1.4). Not locked: the orchestrator runs `gate.sh lock KERNEL` after the delta review. |
| Regenerate | `grep -rn '"T-KRN-' tests/kernel/src` |

Every test method carries `@DisplayName("T-KRN-NN K-NN …")`, and every class carries `@Tag("KERNEL")` (integration tests inherit it from `KernelIntegrationTest`). Parameterized tests count once below. Totals: 184 tests (131 unit, 53 integration); the unit tests expand to 261 invocations.

## Coverage per behaviour

| K-ID | Foundations | Tests |
|---|---|---|
| K-01 | §5.1 | 3 |
| K-02 | §5.1 | 5 |
| K-03 | §5.1 | 2 |
| K-04 | §5.1 | 3 |
| K-05 | §5.1 | 2 |
| K-06 | §5.1 | 2 |
| K-07 | §5.2 | 4 |
| K-08 | §5.2.1 | 6 |
| K-10 | §5.2 | 6 |
| K-11 | §5.2 | 5 |
| K-12 | §5.2 | 3 |
| K-13 | §5.2 | 4 |
| K-14 | §5.2 | 3 |
| K-15 | §5.2 | 4 |
| K-16 | §5.2 | 5 |
| K-17 | §5.2 | 3 |
| K-18 | §5.2 | 3 |
| K-19 | §5.2 | 2 |
| K-20 | §5.3 | 9 |
| K-21 | §5.3 | 6 |
| K-22 | §5.3 | 7 |
| K-23 | §5.3 | 4 |
| K-24 | §5.3 | 2 |
| K-25 | §5.3 | 2 |
| K-30 | §5.4 | 3 |
| K-31 | §5.4 | 3 |
| K-32 | §5.4 | 5 |
| K-40 | §5.5 | 13 |
| K-41 | §5.5 | 5 |
| K-42 | §5.5 | 2 |
| K-43 | §5.5 | 1 |
| K-44 | §5.5 | 5 |
| K-45 | §5.2 | 5 |
| K-46 | §5.5 | 4 |
| K-47 | §5.5 | 9 |
| K-50 | §6.2 | 2 |
| K-51 | §6.2 | 2 |
| K-52 | §6.2 | 2 |
| K-53 | §6.2 | 1 |
| K-54 | §6.2 | 1 |
| K-55 | §6.2 | 1 |
| K-60 | §6.3 | 2 |
| K-61 | §6.3 | 1 |
| K-62 | §6.3 | 1 |
| K-63 | §6.3 | 2 |
| K-64 | §6.3 | 1 |
| K-65 | §6.3 | 2 |
| K-66 | §6.3 | 1 |
| K-70 | §9.1, §9.2 | 2 |
| K-71 | §9.1 | 1 |
| K-72 | §9.1 | 1 |
| K-73 | §9.2 | 3 |
| R24 | §4 R24, §6.4, §7.4; questions.md §J P1-ARCH-Q6 | 3 |
| §5.9 | §5.9 | 5 |

## Test list

| K-ID | Test ID | Class#method | Source set | Foundations | Behaviour asserted |
|---|---|---|---|---|---|
| K-01 | T-KRN-01 | `EntityAndAggregateRootTest#entityRejectsNullId` | test | §5.1 | Entity constructor rejects a null id with NullPointerException |
| K-01 | T-KRN-02 | `EntityAndAggregateRootTest#aggregateRejectsNullId` | test | §5.1 | AggregateRoot constructors reject a null id with NullPointerException |
| K-01 | T-KRN-03 | `EntityAndAggregateRootTest#idIsExposed` | test | §5.1 | id() returns the id given to the constructor |
| K-02 | T-KRN-04 | `EntityAndAggregateRootTest#sameClassSameIdIsEqual` | test | §5.1 | entities of the same concrete class with equal ids are equal |
| K-02 | T-KRN-05 | `EntityAndAggregateRootTest#sameClassDifferentIdIsNotEqual` | test | §5.1 | entities of the same class with different ids are not equal |
| K-02 | T-KRN-06 | `EntityAndAggregateRootTest#differentClassSameIdIsNotEqual` | test | §5.1 | an entity is never equal to a different class with the same id |
| K-02 | T-KRN-07 | `EntityAndAggregateRootTest#notEqualToNullOrId` | test | §5.1 | an entity is not equal to null or to its bare id |
| K-02 | T-KRN-08 | `EntityAndAggregateRootTest#hashCodeFromIdOnly` | test | §5.1 | hashCode is derived from the id only (state changes do not alter it) |
| K-03 | T-KRN-09 | `EntityAndAggregateRootTest#raiseNullThrows` | test | §5.1 | raise(null) throws NullPointerException and records nothing |
| K-03 | T-KRN-10 | `EntityAndAggregateRootTest#raisedEventsKeepOrder` | test | §5.1 | raised events are kept in call order |
| K-04 | T-KRN-11 | `EntityAndAggregateRootTest#domainEventsUnmodifiable` | test | §5.1 | domainEvents() is unmodifiable |
| K-04 | T-KRN-12 | `EntityAndAggregateRootTest#domainEventsDoesNotClear` | test | §5.1 | domainEvents() does not clear the recorded events |
| K-04 | T-KRN-13 | `EntityAndAggregateRootTest#domainEventsIsSnapshot` | test | §5.1 | domainEvents() is a snapshot: later raises do not change it |
| K-05 | T-KRN-14 | `EntityAndAggregateRootTest#pullReturnsAndClears` | test | §5.1 | pullDomainEvents() returns all events in order, then an empty list |
| K-05 | T-KRN-15 | `EntityAndAggregateRootTest#pullAfterPull` | test | §5.1 | events raised after a pull are returned by the next pull only |
| K-06 | T-KRN-16 | `EntityAndAggregateRootTest#newAggregateVersionZero` | test | §5.1 | version() of a new aggregate is 0 |
| K-06 | T-KRN-17 | `EntityAndAggregateRootTest#rehydrationSetsVersion` | test | §5.1 | the rehydration constructor sets the version; raising does not change it |
| K-07 | T-KRN-54 | `TypedIdsTest#jobSeekerIdForUserAccount` | test | §5.2 | JobSeekerId.forUserAccount(u).value() equals u.value() |
| K-07 | T-KRN-55 | `TypedIdsTest#adminIdForUserAccount` | test | §5.2 | AdminId.forUserAccount(u).value() equals u.value() |
| K-07 | T-KRN-56 | `TypedIdsTest#forUserAccountNull` | test | §5.2 | forUserAccount(null) throws NullPointerException |
| K-07 | T-KRN-57 | `TypedIdsTest#employerIdHasNoForUserAccount` | test | §5.2 | EmployerId is separate: there is no EmployerId.forUserAccount |
| K-08 | T-KRN-95 | `SchemaOrgRecordsTest#noValidation` | test | §5.2.1 | CanonicalJobPosting does no business validation (all-null fields are accepted) |
| K-08 | T-KRN-96 | `SchemaOrgRecordsTest#noComplianceRules` | test | §5.2.1 | CanonicalJobPosting accepts values that violate compliance rules (e.g. validThrough before datePosted, min > max) |
| K-08 | T-KRN-97 | `SchemaOrgRecordsTest#nullListsBecomeEmpty` | test | §5.2.1 | null list components become empty lists |
| K-08 | T-KRN-98 | `SchemaOrgRecordsTest#listsAreCopied` | test | §5.2.1 | list components are defensive copies (later changes to the source list are not visible) |
| K-08 | T-KRN-99 | `SchemaOrgRecordsTest#listsAreUnmodifiable` | test | §5.2.1 | list components are unmodifiable |
| K-08 | T-KRN-100 | `SchemaOrgRecordsTest#valueEquality` | test | §5.2.1 | CanonicalJobPosting and CanonicalLocation are value-equal |
| K-10 | T-KRN-48 | `TypedIdsTest#nullValueThrows` | test | §5.2 | a typed id rejects a null value with NullPointerException |
| K-10 | T-KRN-49 | `TypedIdsTest#ofInvalidFails` | test | §5.2 | of("not-a-uuid") returns failure COMMON_INVALID_ID |
| K-10 | T-KRN-50 | `TypedIdsTest#ofValidSucceeds` | test | §5.2 | of(uuid string) returns a success holding that UUID |
| K-10 | T-KRN-51 | `TypedIdsTest#toStringIsUuid` | test | §5.2 | toString() returns the UUID string |
| K-10 | T-KRN-52 | `TypedIdsTest#newIdUsesGenerator` | test | §5.2 | newId(IdGenerator) takes its UUID from the generator |
| K-10 | T-KRN-53 | `TypedIdsTest#valueEquality` | test | §5.2 | typed ids are value-equal by UUID |
| K-11 | T-KRN-58 | `TaxonomyCodesTest#acceptsValid` | test | §5.2 | of() accepts non-blank codes of at most 64 chars matching the pattern |
| K-11 | T-KRN-59 | `TaxonomyCodesTest#rejectsInvalid` | test | §5.2 | of() returns failure COMMON_INVALID_TAXONOMY_CODE for blank, too long or malformed codes |
| K-11 | T-KRN-60 | `TaxonomyCodesTest#trimsAndComparesExactly` | test | §5.2 | of() trims the input; equality is by the exact trimmed value |
| K-11 | T-KRN-61 | `TaxonomyCodesTest#trimBeforeLength` | test | §5.2 | trimming happens before the length check (64 chars plus padding is valid) |
| K-11 | T-KRN-62 | `TaxonomyCodesTest#constructorRejects` | test | §5.2 | the canonical constructor rejects invalid codes with IllegalArgumentException |
| K-12 | T-KRN-63 | `ValueObjectsTest#rejectsBelowOne` | test | §5.2 | TaxonomyVersion rejects values below 1 with IllegalArgumentException |
| K-12 | T-KRN-64 | `ValueObjectsTest#nextIncrements` | test | §5.2 | next() returns value + 1 |
| K-12 | T-KRN-65 | `ValueObjectsTest#orderedByValue` | test | §5.2 | TaxonomyVersion is ordered by value |
| K-13 | T-KRN-66 | `ValueObjectsTest#parsesArabic` | test | §5.2 | Language.of parses ar case-insensitively |
| K-13 | T-KRN-67 | `ValueObjectsTest#parsesEnglish` | test | §5.2 | Language.of parses en case-insensitively |
| K-13 | T-KRN-68 | `ValueObjectsTest#unknownFails` | test | §5.2 | an unknown language returns failure COMMON_UNSUPPORTED_LANGUAGE |
| K-13 | T-KRN-69 | `ValueObjectsTest#closedSet` | test | §5.2 | Language is exactly AR, EN and a ValueObject |
| K-14 | T-KRN-70 | `ValueObjectsTest#bothPresent` | test | §5.2 | LocalizedText.of with both texts succeeds; in(AR)=ar and in(EN)=en |
| K-14 | T-KRN-71 | `ValueObjectsTest#incompleteFails` | test | §5.2 | a blank or missing text returns failure COMMON_LOCALIZED_TEXT_INCOMPLETE |
| K-14 | T-KRN-72 | `ValueObjectsTest#constructorRejects` | test | §5.2 | the canonical constructor rejects a blank text with IllegalArgumentException |
| K-15 | T-KRN-73 | `ValueObjectsTest#localityOptional` | test | §5.2 | Location keeps governorate and locality; locality is optional and never defaulted |
| K-15 | T-KRN-74 | `ValueObjectsTest#constructorRejectsBlankGovernorate` | test | §5.2 | the canonical constructor rejects a blank governorate (IllegalArgumentException; null: NPE or IAE) |
| K-15 | T-KRN-75 | `ValueObjectsTest#ofRejectsBlankGovernorate` | test | §5.2 | Location.of returns failure COMMON_INVALID_LOCATION for a blank governorate |
| K-15 | T-KRN-76 | `ValueObjectsTest#ofAcceptsUnknownCodes` | test | §5.2 | Location.of accepts any non-blank governorate code (list validity is not a kernel rule) |
| K-16 | T-KRN-77 | `ValueObjectsTest#emptyBoundsDefaultCurrency` | test | §5.2 | both bounds may be empty; a null currency defaults to ILS |
| K-16 | T-KRN-78 | `ValueObjectsTest#singleBound` | test | §5.2 | either bound alone is accepted; a given currency is kept |
| K-16 | T-KRN-79 | `ValueObjectsTest#orderedBounds` | test | §5.2 | min <= max is accepted, including min = max and zero |
| K-16 | T-KRN-80 | `ValueObjectsTest#invalidRanges` | test | §5.2 | negative bounds or min > max return failure COMMON_INVALID_SALARY_RANGE |
| K-16 | T-KRN-81 | `ValueObjectsTest#constructorRejects` | test | §5.2 | the canonical constructor rejects invalid ranges with IllegalArgumentException |
| K-17 | T-KRN-82 | `ValueObjectsTest#validRanges` | test | §5.2 | bounds are nullable, >= 0 and min <= max |
| K-17 | T-KRN-83 | `ValueObjectsTest#constructorRejects` | test | §5.2 | the canonical constructor rejects negative bounds or min > max with IllegalArgumentException |
| K-17 | T-KRN-84 | `ValueObjectsTest#ofRejects` | test | §5.2 | ExperienceRange.of returns failure COMMON_INVALID_EXPERIENCE_RANGE for invalid input |
| K-18 | T-KRN-85 | `ValueObjectsTest#constructorRejects` | test | §5.2 | EducationLevel rejects a blank code or a negative rank (IllegalArgumentException; null code: NPE or IAE) |
| K-18 | T-KRN-86 | `ValueObjectsTest#isAtLeastByRank` | test | §5.2 | isAtLeast compares rank (equal rank counts, code is ignored) |
| K-18 | T-KRN-87 | `ValueObjectsTest#orderedByRank` | test | §5.2 | EducationLevel is ordered by rank |
| K-19 | T-KRN-88 | `ValueObjectsTest#workArrangement` | test | §5.2 | WorkArrangement is exactly PHYSICAL, ONLINE, HYBRID |
| K-19 | T-KRN-89 | `ValueObjectsTest#contractType` | test | §5.2 | ContractType is exactly FULL_TIME, PART_TIME, TRAINING, PROJECT_BASED |
| K-20 | T-KRN-18 | `ErrorTest#rejectsMalformedCodes` | test | §5.3 | Error rejects malformed codes with IllegalArgumentException |
| K-20 | T-KRN-19 | `ErrorTest#rejectsNullCode` | test | §5.3 | Error rejects a null code with IllegalArgumentException |
| K-20 | T-KRN-20 | `ErrorTest#acceptsWellFormedCodes` | test | §5.3 | Error accepts well-formed codes and keeps its three fields |
| K-20 | T-KRN-21 | `ErrorTest#rejectsBlankMessages` | test | §5.3 | Error rejects blank messages with IllegalArgumentException |
| K-20 | T-KRN-22 | `ErrorTest#rejectsNullMessage` | test | §5.3 | Error rejects a null message with IllegalArgumentException |
| K-20 | T-KRN-23 | `ErrorTest#rejectsNullKind` | test | §5.3 | Error rejects a null kind with IllegalArgumentException |
| K-20 | T-KRN-24 | `ErrorTest#factoriesSetKind` | test | §5.3 | each Error factory sets the matching ErrorKind and keeps code and message |
| K-20 | T-KRN-25 | `ErrorTest#factoriesValidate` | test | §5.3 | Error factories apply the same validation as the constructor |
| K-20 | T-KRN-26 | `ErrorTest#errorKinds` | test | §5.3 | ErrorKind is exactly the eight kinds of Foundations §5.3 |
| K-21 | T-KRN-28 | `ResultTest#successHoldsValue` | test | §5.3 | success(v).value() returns v and the result is a success |
| K-21 | T-KRN-29 | `ResultTest#voidSuccess` | test | §5.3 | success() is a Result<Void> success with a null value |
| K-21 | T-KRN-30 | `ResultTest#failureHoldsError` | test | §5.3 | failure(e).error() returns e and the result is a failure |
| K-21 | T-KRN-31 | `ResultTest#valueOnFailureThrows` | test | §5.3 | value() on a failure throws IllegalStateException |
| K-21 | T-KRN-32 | `ResultTest#errorOnSuccessThrows` | test | §5.3 | error() on a success throws IllegalStateException |
| K-21 | T-KRN-33 | `ResultTest#failureNullThrows` | test | §5.3 | failure(null) throws NullPointerException |
| K-22 | T-KRN-34 | `ResultTest#mapOnSuccess` | test | §5.3 | map applies the function on success |
| K-22 | T-KRN-35 | `ResultTest#mapOnFailure` | test | §5.3 | map on a failure passes the failure through and does not invoke the function |
| K-22 | T-KRN-36 | `ResultTest#flatMapOnSuccess` | test | §5.3 | flatMap applies the function on success (success or failure result) |
| K-22 | T-KRN-37 | `ResultTest#flatMapOnFailure` | test | §5.3 | flatMap on a failure passes the failure through and does not invoke the function |
| K-22 | T-KRN-38 | `ResultTest#ensureHolds` | test | §5.3 | ensure keeps a success whose condition holds |
| K-22 | T-KRN-39 | `ResultTest#ensureFails` | test | §5.3 | ensure turns a success whose condition fails into failure(ifFalse) |
| K-22 | T-KRN-40 | `ResultTest#ensureOnFailure` | test | §5.3 | ensure on a failure passes it through and does not evaluate the condition |
| K-23 | T-KRN-41 | `ResultTest#foldSuccess` | test | §5.3 | fold invokes only the success branch on success |
| K-23 | T-KRN-42 | `ResultTest#foldFailure` | test | §5.3 | fold invokes only the failure branch on failure, with the error |
| K-23 | T-KRN-43 | `ResultTest#sideEffectsOnSuccess` | test | §5.3 | onSuccess/onFailure invoke exactly the matching action on success |
| K-23 | T-KRN-44 | `ResultTest#sideEffectsOnFailure` | test | §5.3 | onSuccess/onFailure invoke exactly the matching action on failure |
| K-24 | T-KRN-45 | `ResultTest#firstFailureInOrder` | test | §5.3 | firstFailure returns the first failure in argument order |
| K-24 | T-KRN-46 | `ResultTest#firstFailureNone` | test | §5.3 | firstFailure returns success() when no argument failed (also for no arguments) |
| K-25 | T-KRN-27 | `ErrorTest#errorValueEquality` | test | §5.3 | Error is value-equal (record semantics) |
| K-25 | T-KRN-47 | `ResultTest#resultValueEquality` | test | §5.3 | Result is value-equal (records) |
| K-30 | T-KRN-101 | `EventEnvelopeTest#completeEnvelope` | test | §5.4 | a complete envelope keeps every field; causationId may be null |
| K-30 | T-KRN-102 | `EventEnvelopeTest#rejectsNulls` | test | §5.4 | the envelope rejects null eventId, eventType, occurredAt, aggregateType, aggregateId, correlationId, payload |
| K-30 | T-KRN-103 | `EventEnvelopeTest#rejectsVersionBelowOne` | test | §5.4 | the envelope rejects a version below 1 with IllegalArgumentException |
| K-31 | T-KRN-104 | `IntegrationEventsTest#typeOfReturnsAnnotation` | test | §5.4 | typeOf returns the @IntegrationEventType annotation (version defaults to 1) |
| K-31 | T-KRN-105 | `IntegrationEventsTest#typeOfExplicitVersion` | test | §5.4 | typeOf returns an explicit version |
| K-31 | T-KRN-106 | `IntegrationEventsTest#typeOfWithoutAnnotation` | test | §5.4 | typeOf on a record without the annotation throws IllegalArgumentException |
| K-32 | T-KRN-107 | `PageTest#rejectsInvalidNumbers` | test | §5.4 | Page rejects page < 0, size < 1 and totalItems < 0 with IllegalArgumentException |
| K-32 | T-KRN-108 | `PageTest#rejectsNullItems` | test | §5.4 | Page rejects null items |
| K-32 | T-KRN-109 | `PageTest#itemsUnmodifiableCopy` | test | §5.4 | items is an unmodifiable copy |
| K-32 | T-KRN-110 | `PageTest#empty` | test | §5.4 | empty(p, s) has no items and totalItems = 0 |
| K-32 | T-KRN-111 | `PageTest#emptyValidates` | test | §5.4 | empty(p, s) applies the same page and size rules |
| K-40 | T-KRN-116 | `InMemoryBusTest#sendRoutesToOneHandler` | test | §5.5 | send routes to exactly the one handler registered for the command's class |
| K-40 | T-KRN-117 | `InMemoryBusTest#routesAcrossHandlerSets` | test | §5.5 | routing works across several HandlerSets |
| K-40 | T-KRN-118 | `InMemoryBusTest#duplicateCommandHandlerFails` | test | §5.5 | two handlers for the same command type fail at construction with IllegalStateException |
| K-40 | T-KRN-119 | `InMemoryBusTest#unregisteredCommandFails` | test | §5.5 | sending an unregistered command throws IllegalStateException |
| K-40 | T-KRN-120 | `InMemoryBusTest#askRoutesToOneHandler` | test | §5.5 | ask routes to exactly the one handler registered for the query's class |
| K-40 | T-KRN-121 | `InMemoryBusTest#duplicateQueryHandlerFails` | test | §5.5 | two handlers for the same query type fail at construction with IllegalStateException |
| K-40 | T-KRN-122 | `InMemoryBusTest#unregisteredQueryFails` | test | §5.5 | asking an unregistered query throws IllegalStateException |
| K-40 | T-KRN-130 | `CommandBusIT#routesToHandler` | integrationTest | §5.5 | CommandBus.send routes the command to its registered handler |
| K-40 | T-KRN-131 | `CommandBusIT#unregisteredCommand` | integrationTest | §5.5 | sending an unregistered command throws IllegalStateException |
| K-40 | T-KRN-132 | `CommandBusIT#duplicateRegistrationFailsAtStartup` | integrationTest | §5.5 | two handlers for the same command type fail at startup with IllegalStateException |
| K-40 | T-KRN-140 | `QueryBusIT#routesToHandler` | integrationTest | §5.5 | QueryBus.ask routes the query to its registered handler |
| K-40 | T-KRN-141 | `QueryBusIT#unregisteredQuery` | integrationTest | §5.5 | asking an unregistered query throws IllegalStateException |
| K-40 | T-KRN-181 | `QueryBusIT#duplicateQueryRegistrationFailsAtStartup` | integrationTest | §5.5 | two handlers for the same query type fail at startup with IllegalStateException |
| K-41 | T-KRN-123 | `InMemoryBusTest#failureReturned` | test | §5.5 | a handler Failure is returned unchanged by send |
| K-41 | T-KRN-124 | `InMemoryBusTest#exceptionPropagates` | test | §5.5 | an exception thrown by a handler propagates out of send |
| K-41 | T-KRN-133 | `CommandBusIT#successCommits` | integrationTest | §5.5 | a Success commits the aggregate row and the outbox row together |
| K-41 | T-KRN-134 | `CommandBusIT#failureRollsBackAndIsReturned` | integrationTest | §5.5 | a Failure rolls the transaction back and is returned unchanged |
| K-41 | T-KRN-135 | `CommandBusIT#exceptionRollsBackAndPropagates` | integrationTest | §5.5 | an exception rolls the transaction back and propagates |
| K-42 | T-KRN-142 | `QueryBusIT#readOnlyTransaction` | integrationTest | §5.5 | ask runs in a read-only transaction: a write inside a query does not persist |
| K-42 | T-KRN-143 | `QueryBusIT#publishInsideQueryFails` | integrationTest | §5.5 | EventPublisher.publish inside a query handler throws IllegalStateException; no outbox row |
| K-43 | T-KRN-144 | `EventPublisherIT#publishOutsideTransactionFails` | integrationTest | §5.5 | EventPublisher.publish outside a command/handler transaction throws IllegalStateException |
| K-44 | T-KRN-145 | `EventPublisherIT#correlationDuringSend` | integrationTest | §5.5 | during send the MessageContext has a correlationId that every published envelope inherits |
| K-44 | T-KRN-146 | `EventPublisherIT#newCorrelationPerSend` | integrationTest | §5.5 | without an incoming correlation id each send gets a new UUID |
| K-44 | T-KRN-147 | `EventPublisherIT#incomingCorrelationHeader` | integrationTest | §5.5 | an incoming X-Correlation-Id becomes the correlationId of the send and is echoed |
| K-44 | T-KRN-148 | `EventPublisherIT#generatedCorrelationHeader` | integrationTest | §5.5 | without X-Correlation-Id a new UUID is generated, used for the send and echoed |
| K-44 | T-KRN-171 | `InboxIT#contextDuringHandling` | integrationTest | §5.5 | during event handling the MessageContext has the envelope's correlationId, causationId = eventId and a SYSTEM actor |
| K-45 | T-KRN-90 | `SecurityTypesTest#guest` | test | §5.2 | Actor.guest() has roles {GUEST}, no user id, mfaVerified=false, type GUEST |
| K-45 | T-KRN-91 | `SecurityTypesTest#system` | test | §5.2 | Actor.system() has no roles, no user id and type SYSTEM |
| K-45 | T-KRN-92 | `SecurityTypesTest#isAdministrative` | test | §5.2 | Role.isAdministrative() is true exactly for ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER |
| K-45 | T-KRN-93 | `SecurityTypesTest#nineRoles` | test | §5.2 | Role is exactly the nine roles of Foundations §3.7 |
| K-45 | T-KRN-94 | `SecurityTypesTest#hasRoles` | test | §5.2 | hasRole and hasAnyRole reflect the actor's roles |
| K-46 | T-KRN-112 | `ModuleIdTest#schema` | test | §5.5 | schema() replaces dashes by underscores |
| K-46 | T-KRN-113 | `ModuleIdTest#rejectsMalformedFolder` | test | §5.5 | the folder must match ^[a-z]+(-[a-z]+)*$ |
| K-46 | T-KRN-114 | `ModuleIdTest#rejectsNullFolder` | test | §5.5 | a null folder is rejected |
| K-46 | T-KRN-115 | `ModuleIdTest#valueEquality` | test | §5.5 | ModuleId is value-equal |
| K-47 | T-KRN-125 | `InMemoryBusTest#nestedCrossModuleSend` | test | §5.5 | a nested cross-module send returns the callee's Result to the caller |
| K-47 | T-KRN-126 | `InMemoryBusTest#ownModuleSendFails` | test | §5.5 | a handler sending a command of its own module gets IllegalStateException |
| K-47 | T-KRN-149 | `NestedCallsIT#nestedSendCommits` | integrationTest | §5.5 | a nested cross-module send commits on its own and returns B's Result to A |
| K-47 | T-KRN-150 | `NestedCallsIT#outerFailureKeepsInner` | integrationTest | §5.5 | a later Failure of A does not undo B's committed change and outbox rows |
| K-47 | T-KRN-151 | `NestedCallsIT#outerExceptionKeepsInner` | integrationTest | §5.5 | a later exception in A does not undo B's committed change and outbox rows |
| K-47 | T-KRN-152 | `NestedCallsIT#innerFailureRollsBackOnlyInner` | integrationTest | §5.5 | a Failure of B rolls back only B; A receives the Failure and commits |
| K-47 | T-KRN-153 | `NestedCallsIT#ownModuleSendFails` | integrationTest | §5.5 | a handler sending a command of its own module gets IllegalStateException |
| K-47 | T-KRN-154 | `NestedCallsIT#nestedAsk` | integrationTest | §5.5 | a nested ask joins the outer transaction (sees its uncommitted row) and returns the callee's Result; publish inside it throws IllegalStateException |
| K-47 | T-KRN-155 | `NestedCallsIT#contextPropagates` | integrationTest | §5.5 | MessageContext (correlation, causation, actor) propagates unchanged into the nested send |
| K-50 | T-KRN-136 | `CommandBusIT#outboxRowAfterSuccess` | integrationTest | §6.2 | after a successful send the outbox row carries the §6.1 envelope fields and status PENDING |
| K-50 | T-KRN-137 | `CommandBusIT#oneRowPerEvent` | integrationTest | §6.2 | one outbox row per published event, in publish order |
| K-51 | T-KRN-138 | `CommandBusIT#noOutboxAfterFailure` | integrationTest | §6.2 | after a failed send there is no outbox row and no aggregate change |
| K-51 | T-KRN-139 | `CommandBusIT#noOutboxAfterException` | integrationTest | §6.2 | after a throwing send there is no outbox row and no aggregate change |
| K-52 | T-KRN-156 | `OutboxRelayIT#deliveredInPositionOrder` | integrationTest | §6.2 | outbox rows are delivered in position order (per aggregate, across sends) |
| K-52 | T-KRN-157 | `OutboxRelayIT#failedDeliveryHoldsAggregate` | integrationTest | §6.2 | a failed delivery holds back later events of the same aggregate until the retry succeeds; other aggregates continue |
| K-53 | T-KRN-158 | `OutboxRelayIT#publishedAfterAllInboxes` | integrationTest | §6.2 | the outbox row becomes PUBLISHED only after every subscriber inbox has it, exactly once per subscription |
| K-54 | T-KRN-159 | `OutboxRelayIT#noSubscribersPublished` | integrationTest | §6.2 | an event type with no subscribers is marked PUBLISHED |
| K-55 | T-KRN-160 | `OutboxRelayIT#endToEndWithinOneSecond` | integrationTest | §6.2 | end to end, a published event reaches a subscriber handler within 1 s under no load |
| K-60 | T-KRN-161 | `InboxIT#duplicateDeliveryHandledOnce` | integrationTest | §6.3 | delivering the same (real, already delivered) outbox record again results in one handler invocation and one PROCESSED row |
| K-60 | T-KRN-162 | `InboxIT#receiveDedupes` | integrationTest | §6.3 | InboxStore.receive returns false for an (eventId, handler) it already has |
| K-61 | T-KRN-163 | `InboxIT#eachHandlerOwnRow` | integrationTest | §6.3 | handlers in the same and in different modules each get their own inbox row and invocation |
| K-62 | T-KRN-164 | `InboxIT#throwingHandlerRetried` | integrationTest | §6.3 | a throwing handler: its changes and outbox rows roll back, the row is FAILED with attempts=1, then retried after the backoff |
| K-63 | T-KRN-165 | `InboxIT#failedBlocksSameAggregate` | integrationTest | §6.3 | a later event of the same aggregate waits while an earlier one is FAILED (exception); other aggregates continue |
| K-63 | T-KRN-166 | `InboxIT#unavailableBlocksSameAggregate` | integrationTest | §6.3 | a Failure of kind UNAVAILABLE is FAILED, retried and blocks later events of the aggregate |
| K-64 | T-KRN-167 | `InboxIT#businessFailureRejected` | integrationTest | §6.3 | a business Failure marks the row REJECTED with the error code, is not retried and does not block |
| K-65 | T-KRN-168 | `InboxIT#deadAfterMaxAttempts` | integrationTest | §6.3 | after max-attempts failures the row is DEAD and keeps blocking later events of the aggregate |
| K-65 | T-KRN-169 | `InboxIT#replayResumesInOrder` | integrationTest | §6.3 | replaying a DEAD row (actuator endpoint) makes processing resume in order |
| K-66 | T-KRN-170 | `InboxIT#handlerEventsInheritCorrelation` | integrationTest | §6.3 | events published by a handler carry the incoming correlationId and causationId = incoming eventId |
| K-70 | T-KRN-174 | `ProblemDetailsIT#kindMapsToStatus` | integrationTest | §9.1, §9.2 | each ErrorKind maps to its §9.1 status with a problem+json body carrying code and correlationId |
| K-70 | T-KRN-175 | `ProblemDetailsIT#correlationIdInProblem` | integrationTest | §9.1, §9.2 | the problem body's correlationId is the request's X-Correlation-Id |
| K-71 | T-KRN-176 | `ProblemDetailsIT#unexpectedException` | integrationTest | §9.1 | an unexpected exception yields 500 COMMON_INTERNAL_ERROR without exception text in the body |
| K-72 | T-KRN-177 | `ProblemDetailsIT#beanValidation` | integrationTest | §9.1 | Bean Validation failures yield 400 COMMON_VALIDATION_FAILED listing each field |
| K-73 | T-KRN-178 | `ProblemDetailsIT#arabicDetail` | integrationTest | §9.2 | detail is localized by Accept-Language: ar when a message exists |
| K-73 | T-KRN-179 | `ProblemDetailsIT#englishDetail` | integrationTest | §9.2 | Accept-Language: en (and no header) gives the English message |
| K-73 | T-KRN-180 | `ProblemDetailsIT#fallbackDetail` | integrationTest | §9.2 | without a message for the code, detail falls back to Error.message |
| R24 | T-KRN-172 | `NoCrossSchemaForeignKeysIT#noCrossSchemaForeignKeys` | integrationTest | §4 R24, §6.4, §7.4; questions.md §J P1-ARCH-Q6 | no foreign key of any enabled module's migrated schema references another schema |
| R24 | T-KRN-173 | `NoCrossSchemaForeignKeysIT#detectorFindsBrokenSample` | integrationTest | §4 R24, §6.4, §7.4; questions.md §J P1-ARCH-Q6 | broken sample: the detector reports a cross-schema foreign key and ignores a same-schema one |
| R24 | T-KRN-182 | `MigratedContextForeignKeysIT#migratedContextHasNoCrossSchemaForeignKeys` | integrationTest | §4 R24, §6.4, §7.4; questions.md §J P1-ARCH-Q6 | the database migrated by ModuleFlywayMigrator has outbox/inbox in every fixture schema and no cross-schema foreign key |
| §5.9 | T-KRN-127 | `TestFixturesTest#mutableClock` | test | §5.9 | MutableClock returns its fixed instant until advanced |
| §5.9 | T-KRN-128 | `TestFixturesTest#sequentialIdGenerator` | test | §5.9 | SequentialIdGenerator yields distinct, deterministic UUIDs |
| §5.9 | T-KRN-129 | `TestFixturesTest#recordingEventPublisher` | test | §5.9 | RecordingEventPublisher captures events in order, filters by type and clears |
| §5.9 | T-KRN-183 | `TestFixturesTest#testActorsJobSeeker` | test | §5.9 | TestActors.jobSeeker(u) is a USER actor of u with role JOB_SEEKER |
| §5.9 | T-KRN-184 | `TestFixturesTest#testActorsAdmin` | test | §5.9 | TestActors.admin(mfa) is a USER actor with role ADMIN and the given mfaVerified |

## Fixtures (test-only, inside tests/kernel; nothing under src/)

- Unit: `org.jobsite.kernel.fixture` — `SampleId` (typed id), `SampleAggregate`, `SampleEntity`/`DerivedSampleEntity`/`OtherEntity`, `SampleEvent`, three integration-event records (annotated, versioned, unannotated).
- Integration: `org.jobsite.kernel.integration.support` — `KernelTestApplication` (`@SpringBootConfiguration @EnableAutoConfiguration @ImportTestcontainers(PostgresTestContainer.class) @Import(KernelInfrastructureConfiguration, FixtureModules, KernelSampleController)`); three fixture modules `kernel-alpha` / `kernel-beta` / `kernel-gamma` (schemas `kernel_alpha` …), each with a `ModuleDescriptor` and a `HandlerSet` bean, migrations in `src/integrationTest/resources/db/migration/<schema>/V1__fixture.sql`; scripted event handlers (`HandlerScript`: SUCCEED / UNAVAILABLE / REJECT / THROW per handler and aggregate) and a `ContextProbe` recording `MessageContext`; `DuplicateHandlersApplication` for the K-40 startup failures of commands and queries. It has a control run, declares `ModuleDescriptor`s for both modules, and runs on its own database `kernel_duplicate` (S2, S3). `KernelTestApplication` imports both test controllers (B1).
- Deterministic delivery control without touching kernel internals: a `LOCK TABLE <schema>.inbox IN SHARE MODE` on a separate connection blocks delivery (K-50 PENDING, K-53); a temporary `CHECK (aggregate_id <> '<id>') NOT VALID` on `kernel_gamma.inbox` makes delivery of one aggregate fail (K-52 retry/hold-back).
- R24 uses its own `postgres:16-alpine` Testcontainer and Flyway directly (exact §7.4 item 1 configuration, `filesystem:` locations), so it does not depend on the unspecified `ModuleFlywayMigrator` signature. Module discovery = `src/modules/<m>/domain/build.gradle.kts` exists (same rule as `settings.gradle.kts`); currently only `taxonomy`. A broken-sample test (separate database) proves the detector finds a cross-schema FK. In addition, T-KRN-182 runs the same detector on the shared context's database, which the real `ModuleFlywayMigrator` migrated (S9). R24 has nothing to be red about: it is a guard that turns green as soon as the source set compiles.
- `tests/kernel/build.gradle.kts`: `integrationTest` no longer depends on `src/test` output; `-Xmaxerrs 10000` on every compile task (S1). Also added `flyway-core` (integrationTestImplementation), `flyway-database-postgresql` (integrationTestRuntimeOnly) and the `jobsite.rootDir` system property + SQL inputs for `integrationTest`.

## Verification done by the test-designer (outside the repo)

- `gate.sh red KERNEL` (2026-12-01): both `compileTestJava` (593 error lines) and `compileIntegrationTestJava` (296) fail. Every diagnostic is a missing `org.jobsite.buildingblocks.*` type or a direct consequence of one: `@Override` on `aggregateId()` because `IntegrationEvent` is missing, and `Error::validation` etc. resolving to `java.lang.Error` because the import is missing.
- Each source set compiled **on its own** with javac 21 + Error Prone 2.53.0 (same flags as the build) against a scratch stub/reference implementation of every Foundations signature used: 0 errors, 0 warnings. This caught three `CheckReturnValue` errors that would otherwise surface only after step 1.4.
- The unit tests ran against a straightforward reference implementation of §5.1–§5.5 and §5.9: 261/261 invocations pass, so the assertions are satisfiable as written (261/261 after the review changes). The integration tests were compile-checked only (they need the real kernel infrastructure).

## Ambiguities: the literal reading chosen (builder must match, or raise a question before the lock)

| # | Point | Foundations | Reading chosen in the tests |
|---|---|---|---|
| A1 | `Location.of(String, String)` and `ExperienceRange.of(Integer, Integer)` | §5.2 table lists only the records, but gives error codes `COMMON_INVALID_LOCATION` / `COMMON_INVALID_EXPERIENCE_RANGE` and the rule "every VO built from outside input has `static Result<T> of(...)`" | both factories exist and return those failures (T-KRN-75, T-KRN-84) |
| A2 | Exception types not named | K-30 nulls, K-32 null items, K-46 null folder, null governorate (K-15) and null education code (K-18) (N2) | `NullPointerException` **or** `IllegalArgumentException` accepted; K-30 version < 1, K-32 numbers, K-46 malformed folder → `IllegalArgumentException` |
| A3 | `Error` null code/message | §5.3 "else IllegalArgumentException" | null code, null message and null kind → `IllegalArgumentException` (not NPE) |
| A4 | `Actor.guest().type()` | K-45 lists roles, user id, mfa | also asserts `ActorType.GUEST`; `Actor.system().userAccountId()` null per the record comment |
| A5 | `AggregateRoot.domainEvents()` snapshot | K-04 says unmodifiable; §5.1 comment says "unmodifiable snapshot" | snapshot asserted (T-KRN-13) |
| A6 | K-08 list copies | "defensively copied to unmodifiable lists (null → empty)" | applies to `employmentType` and `skills`; equality is value equality of the record |
| A7 | `InMemoryBus` type | §5.6, §5.9 `InMemoryBus.of(HandlerSet...)` | `InMemoryBus implements CommandBus, QueryBus`; duplicate handler → `IllegalStateException` from `of(...)` ("at startup"); own-module nested send → `IllegalStateException`. Event discarding on failure (§5.9) is **deferred**: the link between `InMemoryBus` and `RecordingEventPublisher` is not specified, so it needs a questions.md entry (see Builder contract C6) |
| A8 | `MutableClock` construction | §5.9 "fixed Instant, advance(Duration)" | `new MutableClock(Instant)`, extends `java.time.Clock`; `new SequentialIdGenerator()`, `new RecordingEventPublisher()` (no-arg) |
| A9 | `PostgresTestContainer` shape | §5.9 "singleton postgres:16-alpine with @ServiceConnection" | used as `@ImportTestcontainers(PostgresTestContainer.class)` (a class/interface with a static `@Container @ServiceConnection` field) |
| A10 | Packages of infrastructure types | §5.8 header `org.jobsite.buildingblocks.infrastructure` | `KernelInfrastructureConfiguration`, `ModuleDescriptor`, `EventPublisherFactory`, `PublicEndpoint` all directly in that package (not in `.outbox` / `.inbox` sub-packages) |
| A11 | `EventPublisherFactory` | §5.7 "OutboxEventPublisher (per module, from `EventPublisherFactory.forModule(ModuleId)`)" | a Spring bean provided by `KernelInfrastructureConfiguration`; `forModule` called on the injected instance |
| A12 | `ModuleDescriptor.flywayLocation` format | §5.8, §7.4 | `"classpath:db/migration/<schema>"`; `ModuleFlywayMigrator` migrates each descriptor at startup, also adding `classpath:db/kernel` |
| A13 | Beans the tests inject | §5.5, §5.7, §5.8 | `CommandBus`, `QueryBus`, `MessageContextHolder`, `MessageTransport`, `InboxStore`, `EventPublisherFactory` are beans of `KernelInfrastructureConfiguration`; handlers get `JdbcClient` and the transaction manager from Spring Boot auto-configuration (the test app adds `@EnableAutoConfiguration`, which is harmless if the kernel config also enables it) |
| A14 | Event type resolution | §5.7 `EventTypeRegistry` "built from all HandlerSets" | the subscriber's `IntegrationEventHandler.eventType()` is enough to deserialize its payload |
| A15 | Replay endpoint | §6.3 item 8 "enabled in local/docker profiles only" | test context runs with profiles `local,it` and `management.endpoints.web.exposure.include=health,inbox`; `POST /actuator/inbox/kernel-gamma/{eventId}/kernel-gamma.OnAlphaStepped/replay` with header `X-Stub-User: <uuid>;roles=ADMIN;mfa=true` returns 2xx (no CSRF token sent) |
| A16 | `@PublicEndpoint` + POST | §8.2, R17 | a `@PublicEndpoint` POST without credentials and without a CSRF token reaches the controller in stub mode (K-44 HTTP tests) |
| A17 | Correlation for a send outside HTTP | K-44 "incoming X-Correlation-Id or a new UUID" | each top-level `send` without an incoming id gets a fresh correlation id; causationId of a top-level send is not asserted |
| A18 | K-42 read-only | "runs in a read-only transaction" | asserted by observation: an INSERT inside a query handler is not persisted (exception or not) |
| A19 | K-64 last_error | "error code stored in last_error" | `last_error` **contains** the code; whether a REJECTED handler's own writes commit is not asserted (unspecified) |
| A20 | Inbox handler writes on Failure kind UNAVAILABLE / exception | §6.3 item 3 | asserted rolled back for exceptions (K-62); UNAVAILABLE only asserted as FAILED + retried + blocking |
| A21 | K-40 duplicate at startup (JDBC buses) | "fails at startup with IllegalStateException" | some exception in the cause chain is an `IllegalStateException` (N5); a control run without the duplicate must start; covered for commands and queries |
| A22 | Outbox delivery retry | §6.2 item 4 "backoff in §6.3" | after the delivery fault is removed, the held rows are delivered within 60 s (covers 1 s / 5 s / 30 s backoff) |
| A24 | `ResultResponses` | §5.8 "helper used by controllers: `ok(Result<T>, Function<T,?>)`, …" | static methods on `org.jobsite.buildingblocks.infrastructure.ResultResponses` (`ResultResponses.ok(result, mapper)`) |
| A25 | Problem body | §9.2 example | asserts `code`, `status`, `type = urn:jobsite:problem:<code>`, `correlationId` (UUID) and Content-Type `application/problem+json`; `title`/`instance` not asserted |
| A26 | Message bundles | §9.2 "messages_{en,ar}.properties by code" | Spring `MessageSource` with the default basename `messages`, key = error code; the test classpath provides `messages.properties`, `messages_en.properties`, `messages_ar.properties` (`src/integrationTest/resources`, raw UTF-8); no header → en. Note (N6): these test bundles shadow any kernel bundle with basename `messages` on the test classpath (first match wins), so the builder should keep COMMON_* texts somewhere they still resolve, e.g. a separate basename added to the MessageSource |
| A27 | K-72 error entries | §9.1 "errors: [{field, code, message}]" | one entry per invalid field (`label`, `count`), each with a non-blank `code` and `message`; the code values are not fixed |
| A23 | Timing | K-55 | after a warm-up event, the next event's handler commit is visible within 1 s of `send` returning |

## Builder contract (cite in the step 1.4 builder brief)

The locked kernel tests depend on these points, which Foundations does not spell out. They are decided in `build/questions.md` §K or recorded here before the lock.

| # | Contract | Source | Tests that depend on it |
|---|---|---|---|
| C1 | The REST API is stateless (Bearer JWT or the local header stub, no cookie session); **CSRF is disabled** in both security modes; the actuator inbox replay endpoint allows ADMIN | questions.md §K P1-KRN-S7 (A15, A16) | T-KRN-147, 148 (POST without CSRF token), 169 (replay), 177 (POST) |
| C2 | `PostgresTestContainer` holds a static `@Container @ServiceConnection PostgreSQLContainer<?>` field, so `@ImportTestcontainers(PostgresTestContainer.class)` works | questions.md §K P1-KRN-S8 (A9) | every `KernelIntegrationTest` subclass |
| C3 | `ResultResponses` is a static helper in `org.jobsite.buildingblocks.infrastructure`: `ResultResponses.ok(Result<T>, Function<T, ?>)`; problem `detail` message key = error code | questions.md §K P1-KRN-A24 (A24, A26) | T-KRN-174 … 180 |
| C4 | The after-commit wake-up (§6.2 item 4) only **signals** the relay. Delivery runs on the relay thread, never synchronously inside `afterCommit` on the committing thread. Otherwise `send` blocks on a held inbox lock (`KernelIntegrationTest` has `@Timeout(120 s)` so such a hang fails instead of hanging the gate) | test-auditor S4; needs orchestrator confirmation in §K | T-KRN-136, 158 |
| C5 | All other readings A1–A27 above | questions.md §K "Others … accepted as written" | see table |
| C6 | **Deferred, needs a question:** §5.9 `InMemoryBus` "on Failure discards events recorded during that send only" (how `InMemoryBus` learns about the `RecordingEventPublisher` is unspecified), `EnvelopeFactory` (no signature) and `TestActors.employerOwner(...)` (arguments unspecified). `TestActors.jobSeeker(UserAccountId)` and `admin(boolean)` are tested (T-KRN-183, 184) | test-auditor S6 | none yet |

## Open points for the orchestrator

1. K-70 … K-73: now covered (orchestrator decision); fixture controller `KernelProblemController`; `spring-boot-starter-validation` added to `integrationTestImplementation`.
2. C4 and C6 need entries in questions.md §K; C6 tests are added once the signatures are decided.
3. If any reading in A1–A27 is wrong, the change should be made before `gate.sh lock KERNEL` (A9–A16 depend on infrastructure signatures Foundations does not spell out).

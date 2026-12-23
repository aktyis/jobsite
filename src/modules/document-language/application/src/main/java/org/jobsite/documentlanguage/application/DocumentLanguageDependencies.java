package org.jobsite.documentlanguage.application;

import java.time.Clock;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.documentlanguage.domain.policy.UploadPolicyCatalog;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.port.ContentTypeDetector;
import org.jobsite.documentlanguage.domain.port.MachineTranslationEngine;
import org.jobsite.documentlanguage.domain.port.PublicUrlBuilder;
import org.jobsite.documentlanguage.domain.port.SignedUrlIssuer;
import org.jobsite.documentlanguage.domain.port.TextExtractionEngine;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/** Everything the BC-03 handlers need (Foundations §5.6; trace seam TS-1). */
public record DocumentLanguageDependencies(
    StoredDocumentRepository documents,
    BlobStorage blobStorage,
    ContentTypeDetector contentTypeDetector,
    TextExtractionEngine textExtractionEngine,
    MachineTranslationEngine translationEngine,
    SignedUrlIssuer signedUrlIssuer,
    PublicUrlBuilder publicUrlBuilder,
    UploadPolicyCatalog uploadPolicies,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {}

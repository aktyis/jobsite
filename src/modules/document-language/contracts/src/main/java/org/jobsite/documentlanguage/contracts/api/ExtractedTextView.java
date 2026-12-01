package org.jobsite.documentlanguage.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/**
 * Raw text of a document.
 *
 * @param documentId document id
 * @param text extracted text
 * @param method native or OCR
 */
public record ExtractedTextView(DocumentId documentId, String text, ExtractionMethod method) {}

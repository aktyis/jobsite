package org.jobsite.documentlanguage.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** REST controllers of BC-03 (Foundations §3.1 fixed class; package §12). */
@Configuration(proxyBeanMethods = false)
@Import({
  UploadPolicyController.class,
  SignedContentController.class,
  PublicDocumentController.class
})
public class DocumentLanguageApiConfiguration {}

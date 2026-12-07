package org.jobsite.taxonomy.infrastructure.persistence;

import org.aopalliance.intercept.MethodInterceptor;
import org.jobsite.taxonomy.domain.model.ReleaseVersionTakenException;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.vendor.HibernateJpaDialect;

/**
 * Exception translation for the BC-02 repositories (code review S2). The repositories are plain
 * objects (not {@code @Repository} beans), so raw JPA / Hibernate exceptions would reach the web
 * layer as 500. This proxy translates them: lost races (optimistic lock, unique or FK violation,
 * lock failure) become {@link TaxonomyWriteConflictException}, which the handlers map to a 409
 * module code; every other persistence exception becomes Spring's {@link DataAccessException}.
 */
public final class PersistenceTranslation {

  private static final HibernateJpaDialect DIALECT = new HibernateJpaDialect();

  private PersistenceTranslation() {}

  /** Wraps {@code target} so every call of {@code type}'s methods translates exceptions. */
  public static <T> T translating(T target, Class<T> type) {
    ProxyFactory factory = new ProxyFactory();
    factory.setTarget(target);
    factory.addInterface(type);
    factory.addAdvice(
        (MethodInterceptor)
            invocation -> {
              try {
                return invocation.proceed();
              } catch (RuntimeException ex) {
                throw translate(ex);
              }
            });
    return type.cast(factory.getProxy(type.getClassLoader()));
  }

  static RuntimeException translate(RuntimeException ex) {
    if (ex instanceof ReleaseVersionTakenException
        || ex instanceof TaxonomyWriteConflictException) {
      return ex;
    }
    DataAccessException translated =
        ex instanceof DataAccessException d ? d : DIALECT.translateExceptionIfPossible(ex);
    if (translated instanceof ConcurrencyFailureException
        || translated instanceof DataIntegrityViolationException) {
      return new TaxonomyWriteConflictException("concurrent taxonomy write", ex);
    }
    return translated != null ? translated : ex;
  }
}

package org.jobsite.buildingblocks.contracts;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a staff-only {@code contracts.api} type: officer, admin or other back-office operations.
 *
 * <p>The owning module does not check the staff role itself. The caller (the back-office module,
 * BC-14) checks it before it calls, as package BC-05 Appendix C.3 and §9.3 define. ArchUnit R26
 * therefore allows a dependency on a {@code @StaffOnly} type only from the back-office module, the
 * owning module and the host composition root.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface StaffOnly {}

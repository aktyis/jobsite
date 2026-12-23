package org.jobsite.architecture.rules;

import com.tngtech.archunit.core.domain.JavaClass;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Where the rules look: the module root package (every direct sub-package is a module, Foundations
 * §4 "Module"), the shared kernel package, the host package and the module -> schema map (§2.1,
 * §3.5).
 *
 * <p>The production scope is {@code org.jobsite} / {@code org.jobsite.buildingblocks} / {@code
 * org.jobsite.host}. The fixture scopes ({@code org.jobsite.archfixture..}) reuse the same rules on
 * deliberately good and broken sample code.
 *
 * @param moduleRoot package whose direct sub-packages are modules
 * @param kernel shared-kernel package ({@code buildingblocks})
 * @param host composition-root package
 * @param excluded packages below {@code moduleRoot} that are neither modules nor kernel/host
 * @param schemaByModule module package segment ({@code jobposting}) -> schema ({@code job_posting})
 */
public record Scope(
    String moduleRoot,
    String kernel,
    String host,
    Set<String> excluded,
    Map<String, String> schemaByModule) {

  public static final String BASE_PACKAGE = "org.jobsite";

  private static final Pattern DOT = Pattern.compile("\\.");

  /** Production scope; modules and schemas come from the folders below {@code src/modules}. */
  public static Scope production(Path repoRoot) {
    return new Scope(
        BASE_PACKAGE,
        BASE_PACKAGE + ".buildingblocks",
        BASE_PACKAGE + ".host",
        Set.of(BASE_PACKAGE + ".archfixture", BASE_PACKAGE + ".architecture"),
        schemasFromModuleFolders(repoRoot));
  }

  /** {@code job-posting} -> package {@code jobposting}, schema {@code job_posting} (§3.1, §3.5). */
  public static Map<String, String> schemasFromModuleFolders(Path repoRoot) {
    Path modules = repoRoot.resolve("src/modules");
    Map<String, String> result = new TreeMap<>();
    if (!Files.isDirectory(modules)) {
      return result;
    }
    try (Stream<Path> dirs = Files.list(modules)) {
      dirs.filter(Files::isDirectory)
          .map(p -> p.getFileName().toString())
          .forEach(folder -> result.put(folder.replace("-", ""), folder.replace('-', '_')));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return result;
  }

  public static boolean isIn(String pkg, String root) {
    return pkg.equals(root) || pkg.startsWith(root + ".");
  }

  /** Module package segment of a class, empty for kernel, host and anything outside the root. */
  public Optional<String> moduleOf(JavaClass c) {
    String pkg = c.getPackageName();
    if (!pkg.startsWith(moduleRoot + ".") || isIn(pkg, kernel) || isIn(pkg, host)) {
      return Optional.empty();
    }
    for (String ex : excluded) {
      if (isIn(pkg, ex)) {
        return Optional.empty();
      }
    }
    return segment(pkg, 0);
  }

  /** Layer ({@code domain}, {@code application}, ...); empty for classes in the module root. */
  public Optional<String> layerOf(JavaClass c) {
    return moduleOf(c).flatMap(m -> segment(c.getPackageName(), 1));
  }

  /** Sub-package below the layer ({@code model}, {@code events}, ...), if any. */
  public Optional<String> subPackageOf(JavaClass c) {
    return moduleOf(c).flatMap(m -> segment(c.getPackageName(), 2));
  }

  private Optional<String> segment(String pkg, int index) {
    List<String> parts = Arrays.asList(DOT.split(pkg.substring(moduleRoot.length() + 1)));
    return parts.size() > index ? Optional.of(parts.get(index)) : Optional.empty();
  }

  public boolean inModule(JavaClass c) {
    return moduleOf(c).isPresent();
  }

  public boolean inLayer(JavaClass c, String layer) {
    return layerOf(c).filter(layer::equals).isPresent();
  }

  public boolean inLayer(JavaClass c, String layer, String subPackage) {
    return inLayer(c, layer) && subPackageOf(c).filter(subPackage::equals).isPresent();
  }

  public boolean sameModule(JavaClass a, JavaClass b) {
    Optional<String> ma = moduleOf(a);
    return ma.isPresent() && ma.equals(moduleOf(b));
  }

  public boolean otherModule(JavaClass origin, JavaClass target) {
    Optional<String> mt = moduleOf(target);
    return mt.isPresent() && !mt.equals(moduleOf(origin));
  }

  public boolean inKernel(JavaClass c) {
    return isIn(c.getPackageName(), kernel);
  }

  public boolean inKernel(JavaClass c, String subPackage) {
    return isIn(c.getPackageName(), kernel + "." + subPackage);
  }

  public boolean inHost(JavaClass c) {
    return isIn(c.getPackageName(), host);
  }

  /** Fully qualified name of a kernel type, e.g. {@code kernelType("domain", "ValueObject")}. */
  public String kernelType(String subPackage, String simpleName) {
    return kernel + "." + subPackage + "." + simpleName;
  }

  public Optional<String> schemaOf(String module) {
    return Optional.ofNullable(schemaByModule.get(module));
  }
}

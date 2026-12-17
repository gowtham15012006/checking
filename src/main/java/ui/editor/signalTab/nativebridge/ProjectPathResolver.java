package ui.editor.signalTab.nativebridge;

import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Dynamically discovers project root, native DLLs, and persistent data files
 * across any cloned folder name, launch directory, or target Windows system.
 */
public final class ProjectPathResolver {

    private static volatile Path cachedProjectRoot;
    private static volatile Path tempNativeDir;

    private ProjectPathResolver() {
    }

    /**
     * Dynamically locates the project root directory by walking upward from both
     * the working directory and the running class/JAR location until project markers
     * ({@code pom.xml}, {@code libs/} + {@code src/}, or native data files) are found.
     */
    public static Path findProjectRoot(Class<?> anchorClass) {
        if (cachedProjectRoot != null && Files.isDirectory(cachedProjectRoot)) {
            return cachedProjectRoot;
        }

        List<Path> seeds = new ArrayList<>();
        String userDir = System.getProperty("user.dir");
        if (userDir != null && !userDir.isBlank()) {
            seeds.add(Path.of(userDir).toAbsolutePath().normalize());
        }
        Path codeDir = getCodeSourceDirectory(anchorClass);
        if (codeDir != null) {
            seeds.add(codeDir);
        }

        for (Path seed : seeds) {
            Path cur = seed;
            for (int depth = 0; depth < 6 && cur != null; depth++) {
                if (isProjectRoot(cur)) {
                    cachedProjectRoot = cur;
                    return cur;
                }
                cur = cur.getParent();
            }
        }
        return null;
    }

    private static boolean isProjectRoot(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return false;
        }
        if (Files.isRegularFile(dir.resolve("pom.xml"))) {
            return true;
        }
        if (Files.isDirectory(dir.resolve("libs")) && Files.isDirectory(dir.resolve("src"))) {
            return true;
        }
        return Files.isRegularFile(dir.resolve("astra_engine.dll"))
                && Files.isRegularFile(dir.resolve("published_signals.h5"));
    }

    /**
     * Returns the directory containing the JAR or compiled classes root for {@code anchorClass}.
     */
    public static Path getCodeSourceDirectory(Class<?> anchorClass) {
        if (anchorClass == null) {
            return null;
        }
        try {
            URI uri = anchorClass.getProtectionDomain().getCodeSource().getLocation().toURI();
            Path p = Path.of(uri).toAbsolutePath().normalize();
            return Files.isRegularFile(p) ? p.getParent() : p;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Builds an ordered, deduplicated list of directories to search for project files or DLLs.
     */
    public static List<Path> buildSearchDirectories(Class<?> anchorClass, String... subDirs) {
        Set<Path> dirs = new LinkedHashSet<>();

        Path userDir = null;
        String ud = System.getProperty("user.dir");
        if (ud != null && !ud.isBlank()) {
            userDir = Path.of(ud).toAbsolutePath().normalize();
            addBaseAndSubDirs(dirs, userDir, subDirs);
        }

        Path codeDir = getCodeSourceDirectory(anchorClass);
        if (codeDir != null) {
            addBaseAndSubDirs(dirs, codeDir, subDirs);
        }

        Path projectRoot = findProjectRoot(anchorClass);
        if (projectRoot != null) {
            addBaseAndSubDirs(dirs, projectRoot, subDirs);
        }

        if (userDir != null && userDir.getParent() != null) {
            addBaseAndSubDirs(dirs, userDir.getParent(), subDirs);
        }

        return new ArrayList<>(dirs);
    }

    private static void addBaseAndSubDirs(Set<Path> dirs, Path base, String... subDirs) {
        if (base == null || !Files.isDirectory(base)) {
            return;
        }
        dirs.add(base);
        if (subDirs != null) {
            for (String sub : subDirs) {
                if (sub != null && !sub.isBlank()) {
                    Path candidate = base.resolve(sub).normalize();
                    if (Files.isDirectory(candidate)) {
                        dirs.add(candidate);
                    }
                }
            }
        }
    }

    /**
     * Finds an existing regular file by searching working directory, code location,
     * dynamic project root, and optional subdirectories.
     */
    public static File findExistingFile(Class<?> anchorClass, String fileName, String... subDirs) {
        for (Path dir : buildSearchDirectories(anchorClass, subDirs)) {
            Path candidate = dir.resolve(fileName);
            if (Files.isRegularFile(candidate)) {
                return candidate.toFile();
            }
        }
        return null;
    }

    /**
     * Resolves the primary read/write data file path (for example {@code published_signals.h5})
     * dynamically across the detected project layout without hardcoding any folder name.
     */
    public static File resolvePrimaryDataFile(Class<?> anchorClass, String fileName) {
        File existing = findExistingFile(anchorClass, fileName, "build");
        if (existing != null) {
            return existing;
        }
        Path root = findProjectRoot(anchorClass);
        if (root != null) {
            return root.resolve(fileName).toFile();
        }
        return new File(fileName);
    }

    /**
     * Returns a deduplicated list of the primary data file plus all existing copies
     * found dynamically in the working directory, project root, build directory, and parent.
     */
    public static List<File> findAllExistingDataFiles(Class<?> anchorClass, String fileName) {
        List<File> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        File primary = resolvePrimaryDataFile(anchorClass, fileName);
        addUniqueFile(result, seen, primary);

        for (Path dir : buildSearchDirectories(anchorClass, "build")) {
            File candidate = dir.resolve(fileName).toFile();
            if (candidate.exists() && candidate.isFile()) {
                addUniqueFile(result, seen, candidate);
            }
        }
        return result;
    }

    private static void addUniqueFile(List<File> list, Set<String> seen, File file) {
        if (file == null) {
            return;
        }
        String key;
        try {
            key = file.getCanonicalPath();
        } catch (Exception ignored) {
            key = file.getAbsolutePath();
        }
        if (seen.add(key)) {
            list.add(file);
        }
    }

    /**
     * Loads a native library dynamically by first trying standard library lookup, then
     * searching system/project directories (pre-loading any dependency DLLs and JVM VC++
     * runtime DLLs), and finally extracting bundled classpath resources if present.
     */
    public static boolean loadNativeLibrary(
            Class<?> anchorClass,
            String libBaseName,
            String primaryDllName,
            String[] dependencyDllNames,
            String classpathResourceDir) {

        // 1. Standard java.library.path / current working directory lookup
        try {
            System.loadLibrary(libBaseName);
            return true;
        } catch (Throwable ignored) {
        }

        // 2. Pre-load VC++ runtime DLLs from the running JDK/JRE bin if on Windows
        preloadJdkRuntimeDlls();

        // 3. Search dynamic project / libs / build directories on disk
        List<Path> searchDirs = buildSearchDirectories(
                anchorClass,
                "libs",
                "build",
                "target",
                "src/main/resources/native/win64"
        );

        File primaryFile = findFileInDirs(searchDirs, primaryDllName);
        if (primaryFile != null) {
            Path dllDir = primaryFile.toPath().getParent();
            List<Path> depDirs = new ArrayList<>();
            depDirs.add(dllDir);
            depDirs.addAll(searchDirs);
            loadDependenciesFromDirs(depDirs, dependencyDllNames);
            try {
                System.load(primaryFile.getAbsolutePath());
                return true;
            } catch (Throwable ignored) {
            }
        }

        // 4. Extract from JAR classpath resource into a single shared temp directory
        if (anchorClass != null && classpathResourceDir != null && !classpathResourceDir.isBlank()) {
            try {
                Path extractDir = getOrCreateTempNativeDir();
                if (dependencyDllNames != null) {
                    for (String dep : dependencyDllNames) {
                        Path extractedDep = extractResource(anchorClass, classpathResourceDir + "/" + dep, extractDir.resolve(dep));
                        if (extractedDep != null) {
                            try {
                                System.load(extractedDep.toAbsolutePath().toString());
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
                Path extractedPrimary = extractResource(
                        anchorClass,
                        classpathResourceDir + "/" + primaryDllName,
                        extractDir.resolve(primaryDllName)
                );
                if (extractedPrimary != null) {
                    System.load(extractedPrimary.toAbsolutePath().toString());
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }

        return false;
    }

    private static File findFileInDirs(List<Path> dirs, String fileName) {
        for (Path dir : dirs) {
            Path candidate = dir.resolve(fileName);
            if (Files.isRegularFile(candidate)) {
                return candidate.toFile();
            }
        }
        return null;
    }

    private static void loadDependenciesFromDirs(List<Path> dirs, String[] dependencyDllNames) {
        if (dependencyDllNames == null) {
            return;
        }
        for (String dep : dependencyDllNames) {
            File depFile = findFileInDirs(dirs, dep);
            if (depFile != null) {
                try {
                    System.load(depFile.getAbsolutePath());
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void preloadJdkRuntimeDlls() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) {
            return;
        }
        String javaHome = System.getProperty("java.home");
        if (javaHome == null || javaHome.isBlank()) {
            return;
        }
        Path binDir = Path.of(javaHome, "bin");
        if (!Files.isDirectory(binDir)) {
            return;
        }
        for (String crtDll : new String[]{"vcruntime140.dll", "vcruntime140_1.dll", "msvcp140.dll"}) {
            Path p = binDir.resolve(crtDll);
            if (Files.isRegularFile(p)) {
                try {
                    System.load(p.toAbsolutePath().toString());
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static synchronized Path getOrCreateTempNativeDir() throws Exception {
        if (tempNativeDir == null || !Files.isDirectory(tempNativeDir)) {
            tempNativeDir = Files.createTempDirectory("astra_native_");
            tempNativeDir.toFile().deleteOnExit();
        }
        return tempNativeDir;
    }

    private static Path extractResource(Class<?> anchorClass, String resourcePath, Path destination) {
        try (InputStream in = anchorClass.getResourceAsStream(resourcePath)) {
            if (in == null) {
                return null;
            }
            Files.copy(in, destination, StandardCopyOption.REPLACE_EXISTING);
            destination.toFile().deleteOnExit();
            return destination;
        } catch (Throwable ignored) {
            return null;
        }
    }
}

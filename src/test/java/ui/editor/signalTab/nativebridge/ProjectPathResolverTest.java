package ui.editor.signalTab.nativebridge;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ui.editor.signalTab.outputs.Hdf5BinaryWriter;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ProjectPathResolverTest {

    @Test
    @DisplayName("Dynamic resolver locates project root, libs DLLs, and published_signals.h5")
    void testDynamicProjectAndNativeDiscovery() {
        Path root = ProjectPathResolver.findProjectRoot(ProjectPathResolver.class);
        assertNotNull(root, "Project root should be dynamically located");
        assertTrue(Files.isRegularFile(root.resolve("pom.xml")));

        File hdf5Dll = ProjectPathResolver.findExistingFile(
                Hdf5BinaryWriter.class,
                "hdf5_java.dll",
                "libs", "build", "target"
        );
        assertNotNull(hdf5Dll, "hdf5_java.dll should be located dynamically");
        assertTrue(hdf5Dll.exists());

        File astraDll = ProjectPathResolver.findExistingFile(
                NativeSignalBridge.class,
                "astra_engine.dll",
                "libs", "build", "target", "src/main/resources/native/win64"
        );
        assertNotNull(astraDll, "astra_engine.dll should be located dynamically");
        assertTrue(astraDll.exists());

        File h5Data = ProjectPathResolver.resolvePrimaryDataFile(ProjectPathResolver.class, "published_signals.h5");
        assertNotNull(h5Data);
        assertTrue(h5Data.exists(), "published_signals.h5 should resolve cleanly");
    }

    @Test
    @DisplayName("Dynamic resolver still locates project files when user.dir is a subdirectory or unrelated path")
    void testResolutionIndependentOfWorkingDirectory() throws Exception {
        String originalDir = System.getProperty("user.dir");
        Path tempDir = Files.createTempDirectory("signals_cwd_test_");
        try {
            System.setProperty("user.dir", tempDir.toAbsolutePath().toString());
            File h5Data = ProjectPathResolver.resolvePrimaryDataFile(ProjectPathResolver.class, "published_signals.h5");
            assertNotNull(h5Data);
            assertTrue(h5Data.exists(), "Should locate published_signals.h5 via CodeSource even from temp user.dir");
            assertTrue(NativeSignalBridge.isAvailable(), "NativeSignalBridge must remain available");
            assertTrue(Hdf5BinaryWriter.isAvailable(), "Hdf5BinaryWriter must remain available");
        } finally {
            System.setProperty("user.dir", originalDir);
            Files.deleteIfExists(tempDir);
        }
    }
}

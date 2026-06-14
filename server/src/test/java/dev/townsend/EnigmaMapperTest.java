package dev.townsend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class EnigmaMapperTest {

    @Test
    void constructor_calculatesMappingsDirFromApkPath(@TempDir Path tempDir) {
        Path apkPath = tempDir.resolve("fixture.jar");
        EnigmaMapper mapper = new EnigmaMapper(apkPath);

        Path mappingsDir = mapper.getMappingsDir();
        assertTrue(mappingsDir.toString().endsWith("fixture.mappings"),
                "Mappings dir should be derived from APK basename: " + mappingsDir);
    }

    @Test
    void load_returnsFalse_whenMappingsDirDoesNotExist(@TempDir Path tempDir) throws Exception {
        Path apkPath = tempDir.resolve("fixture.jar");
        EnigmaMapper mapper = new EnigmaMapper(apkPath);

        boolean loaded = mapper.load();

        assertFalse(loaded, "load() should return false when mappings directory doesn't exist");
    }

    @Test
    void renameClass_createsMappingsDirectory(@TempDir Path tempDir) throws Exception {
        Path apkPath = tempDir.resolve("fixture.jar");
        EnigmaMapper mapper = new EnigmaMapper(apkPath);

        mapper.renameClass("com.example.Old", "New");

        Path mappingsDir = mapper.getMappingsDir();
        assertTrue(Files.exists(mappingsDir),
                "renameClass should create the mappings directory: " + mappingsDir);
    }
}

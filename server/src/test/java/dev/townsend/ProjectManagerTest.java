package dev.townsend;

import jadx.api.JadxDecompiler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ProjectManagerTest {

    private ProjectManager projectManager;
    private Path fixtureJar;

    @BeforeEach
    void setUp() throws Exception {
        projectManager = new ProjectManager();
        fixtureJar = TestFixtureBuilder.buildJar();
    }

    @Test
    void load_returnsDecompilerWithExpectedClasses() throws Exception {
        JadxDecompiler decompiler = projectManager.load(fixtureJar.toString());
        assertNotNull(decompiler);

        var classes = decompiler.getClasses();
        var classNames = classes.stream().map(c -> c.getFullName()).toList();

        assertTrue(classNames.contains(TestFixtureBuilder.CLASS_GREETER),
                "Expected to find " + TestFixtureBuilder.CLASS_GREETER);
        assertTrue(classNames.contains(TestFixtureBuilder.CLASS_MATHUTILS),
                "Expected to find " + TestFixtureBuilder.CLASS_MATHUTILS);
    }

    @Test
    void load_returnsCachedInstance_onSecondLoad() throws Exception {
        JadxDecompiler first = projectManager.load(fixtureJar.toString());
        JadxDecompiler second = projectManager.load(fixtureJar.toString());

        assertSame(first, second, "Second load should return cached instance");
    }

    @Test
    void get_returnsNull_beforeLoad() {
        JadxDecompiler decompiler = projectManager.get(fixtureJar.toString());
        assertNull(decompiler);
    }

    @Test
    void get_returnsDecompiler_afterLoad() throws Exception {
        projectManager.load(fixtureJar.toString());
        JadxDecompiler decompiler = projectManager.get(fixtureJar.toString());

        assertNotNull(decompiler);
    }

    @Test
    void load_throwsIllegalArgumentException_whenFileNotFound() {
        String missingPath = "/nonexistent/missing.jar";

        assertThrows(IllegalArgumentException.class, () -> {
            projectManager.load(missingPath);
        });

        var exception = assertThrows(IllegalArgumentException.class, () -> {
            projectManager.load(missingPath);
        });
        assertTrue(exception.getMessage().contains("File not found"),
                "Error message should mention 'File not found'");
    }

    @Test
    void close_removesInstance_andGetReturnsNull() throws Exception {
        projectManager.load(fixtureJar.toString());
        assertNotNull(projectManager.get(fixtureJar.toString()));

        projectManager.close(fixtureJar.toString());

        assertNull(projectManager.get(fixtureJar.toString()));
    }

    @Test
    void close_doesNotThrow_whenPathNotLoaded() {
        String unknownPath = "/some/unknown/path.jar";
        assertDoesNotThrow(() -> {
            projectManager.close(unknownPath);
        });
    }

    @Test
    void closeAll_clearsAllProjects() throws Exception {
        Path fixture1 = TestFixtureBuilder.buildJar();
        Path fixture2 = TestFixtureBuilder.buildJar();

        projectManager.load(fixture1.toString());
        projectManager.load(fixture2.toString());

        assertNotNull(projectManager.get(fixture1.toString()));
        assertNotNull(projectManager.get(fixture2.toString()));

        projectManager.closeAll();

        assertNull(projectManager.get(fixture1.toString()));
        assertNull(projectManager.get(fixture2.toString()));
    }
}

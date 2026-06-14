package dev.townsend.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.townsend.ProjectManager;
import dev.townsend.TestFixtureBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ClassListHandlerTest {

    private ClassListHandler handler;
    private ProjectManager projectManager;
    private Path fixtureJar;

    @BeforeEach
    void setUp() throws Exception {
        projectManager = new ProjectManager();
        handler = new ClassListHandler(projectManager);
        fixtureJar = TestFixtureBuilder.buildJar();
        projectManager.load(fixtureJar.toString());
    }

    @Test
    void handle_returnsClassesArray_containingFixtureClasses() throws Exception {
        JsonObject params = new JsonObject();
        params.addProperty("apk", fixtureJar.toString());

        JsonObject response = handler.handle(params);

        assertTrue(response.has("classes"));
        JsonArray classes = response.getAsJsonArray("classes");

        var classNames = classes.asList().stream()
                .map(el -> el.getAsJsonObject().getAsJsonPrimitive("name").getAsString())
                .toList();

        assertTrue(classNames.contains(TestFixtureBuilder.CLASS_GREETER),
                "Expected to find " + TestFixtureBuilder.CLASS_GREETER);
        assertTrue(classNames.contains(TestFixtureBuilder.CLASS_MATHUTILS),
                "Expected to find " + TestFixtureBuilder.CLASS_MATHUTILS);
    }

    @Test
    void handle_classObjects_haveNamePkgAndIsInnerFields() throws Exception {
        JsonObject params = new JsonObject();
        params.addProperty("apk", fixtureJar.toString());

        JsonObject response = handler.handle(params);
        JsonArray classes = response.getAsJsonArray("classes");

        for (var el : classes) {
            JsonObject classObj = el.getAsJsonObject();
            assertTrue(classObj.has("name"), "Class object should have 'name' field");
            assertTrue(classObj.has("pkg"), "Class object should have 'pkg' field");
            assertTrue(classObj.has("isInner"), "Class object should have 'isInner' field");
        }
    }

    @Test
    void handle_throwsIllegalArgumentException_whenApkNotLoaded() {
        JsonObject params = new JsonObject();
        params.addProperty("apk", "/nonexistent/unloaded.jar");

        assertThrows(IllegalArgumentException.class, () -> {
            handler.handle(params);
        });
    }
}

package dev.townsend.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.townsend.ProjectManager;
import dev.townsend.TestFixtureBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DecompileHandlerTest {

    private DecompileHandler handler;
    private ProjectManager projectManager;
    private Path fixtureJar;

    @BeforeEach
    void setUp() throws Exception {
        projectManager = new ProjectManager();
        handler = new DecompileHandler(projectManager);
        fixtureJar = TestFixtureBuilder.buildJar();
        projectManager.load(fixtureJar.toString());
    }

    @Test
    void handle_decompileGreeter_returnsCodeAndAnnotations() throws Exception {
        JsonObject params = new JsonObject();
        params.addProperty("apk", fixtureJar.toString());
        params.addProperty("className", TestFixtureBuilder.CLASS_GREETER);

        JsonObject response = handler.handle(params);

        assertTrue(response.has("code"), "Response should have 'code' field");
        assertTrue(response.has("annotations"), "Response should have 'annotations' field");

        String code = response.getAsJsonPrimitive("code").getAsString();
        assertTrue(code.contains("Greeter") || code.contains("greet"),
                "Code should contain 'Greeter' or 'greet'");

        JsonArray annotations = response.getAsJsonArray("annotations");
        assertNotNull(annotations, "Annotations should be an array");
    }

    @Test
    void handle_decompileMathUtils_returnsCodeContainingArithmetic() throws Exception {
        JsonObject params = new JsonObject();
        params.addProperty("apk", fixtureJar.toString());
        params.addProperty("className", TestFixtureBuilder.CLASS_MATHUTILS);

        JsonObject response = handler.handle(params);

        assertTrue(response.has("code"));
        String code = response.getAsJsonPrimitive("code").getAsString();
        assertTrue(code.contains("add") || code.contains("multiply"),
                "Code should contain 'add' or 'multiply'");
    }

    @Test
    void handle_throwsIllegalArgumentException_whenApkNotLoaded() {
        JsonObject params = new JsonObject();
        params.addProperty("apk", "/nonexistent/unloaded.jar");
        params.addProperty("className", TestFixtureBuilder.CLASS_GREETER);

        assertThrows(IllegalArgumentException.class, () -> {
            handler.handle(params);
        });
    }

    @Test
    void handle_throwsIllegalArgumentException_whenClassNotFound() {
        JsonObject params = new JsonObject();
        params.addProperty("apk", fixtureJar.toString());
        params.addProperty("className", "com.nonexistent.Unknown");

        assertThrows(IllegalArgumentException.class, () -> {
            handler.handle(params);
        });
    }
}

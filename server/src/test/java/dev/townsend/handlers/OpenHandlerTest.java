package dev.townsend.handlers;

import com.google.gson.JsonObject;
import dev.townsend.ProjectManager;
import dev.townsend.TestFixtureBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class OpenHandlerTest {

    private OpenHandler handler;
    private ProjectManager projectManager;
    private Path fixtureJar;

    @BeforeEach
    void setUp() throws Exception {
        projectManager = new ProjectManager();
        handler = new OpenHandler(projectManager);
        fixtureJar = TestFixtureBuilder.buildJar();
    }

    @Test
    void handle_returnsClassCount_greaterThanZero() throws Exception {
        JsonObject params = new JsonObject();
        params.addProperty("apk", fixtureJar.toString());

        JsonObject response = handler.handle(params);

        assertTrue(response.has("classCount"));
        int classCount = response.getAsJsonPrimitive("classCount").getAsInt();
        assertTrue(classCount >= 2, "Expected at least 2 classes in fixture");
    }

    @Test
    void handle_throwsException_whenFileNotFound() {
        JsonObject params = new JsonObject();
        params.addProperty("apk", "/nonexistent/missing.jar");

        assertThrows(Exception.class, () -> {
            handler.handle(params);
        });
    }
}

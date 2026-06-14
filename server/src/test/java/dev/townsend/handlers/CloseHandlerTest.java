package dev.townsend.handlers;

import com.google.gson.JsonObject;
import dev.townsend.ProjectManager;
import dev.townsend.TestFixtureBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CloseHandlerTest {

    private CloseHandler handler;
    private ProjectManager projectManager;
    private Path fixtureJar;

    @BeforeEach
    void setUp() throws Exception {
        projectManager = new ProjectManager();
        handler = new CloseHandler(projectManager);
        fixtureJar = TestFixtureBuilder.buildJar();
        projectManager.load(fixtureJar.toString());
    }

    @Test
    void handle_returnsEmptyJsonObject() throws Exception {
        JsonObject params = new JsonObject();
        params.addProperty("apk", fixtureJar.toString());

        JsonObject response = handler.handle(params);

        assertTrue(response.entrySet().isEmpty(),
                "Response should be an empty JsonObject");
    }

    @Test
    void handle_removesProject_afterClose() throws Exception {
        JsonObject params = new JsonObject();
        params.addProperty("apk", fixtureJar.toString());

        assertNotNull(projectManager.get(fixtureJar.toString()), "APK should be loaded before close");

        handler.handle(params);

        assertNull(projectManager.get(fixtureJar.toString()),
                "APK should not be loaded after close");
    }

    @Test
    void handle_doesNotThrow_whenPathNotLoaded() {
        JsonObject params = new JsonObject();
        params.addProperty("apk", "/nonexistent/unknown.jar");

        assertDoesNotThrow(() -> {
            handler.handle(params);
        });
    }
}

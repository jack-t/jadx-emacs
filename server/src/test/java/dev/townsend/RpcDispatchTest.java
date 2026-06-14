package dev.townsend;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.townsend.TestFixtureBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class RpcDispatchTest {

    private PrintStream originalOut;
    private PrintStream testOut;
    private ExecutorService executor;
    private ByteArrayOutputStream capturedOutput;

    @BeforeEach
    void setUp() {
        originalOut = System.out;
        capturedOutput = new ByteArrayOutputStream();
        testOut = new PrintStream(capturedOutput, true, StandardCharsets.UTF_8);
        executor = Executors.newFixedThreadPool(2);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        System.setOut(originalOut);
        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);
    }

    private JsonObject sendAndReceive(String jsonLine) throws Exception {
        System.setIn(new ByteArrayInputStream((jsonLine + "\n").getBytes(StandardCharsets.UTF_8)));
        System.setOut(testOut);

        RpcDispatch dispatcher = new RpcDispatch(executor);
        dispatcher.run();

        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);

        String output = capturedOutput.toString(StandardCharsets.UTF_8).trim();
        String[] lines = output.split("\n");
        for (String line : lines) {
            if (!line.trim().isEmpty()) {
                return JsonParser.parseString(line).getAsJsonObject();
            }
        }
        return null;
    }

    @Test
    void handle_unknownMethod_returnsMethodNotFoundError() throws Exception {
        String request = "{\"id\":1,\"method\":\"unknownMethod\",\"params\":{}}";
        JsonObject response = sendAndReceive(request);

        assertNotNull(response);
        assertTrue(response.has("id"));
        assertTrue(response.has("error"));
        JsonObject error = response.getAsJsonObject("error");
        assertEquals("method_not_found", error.getAsJsonPrimitive("code").getAsString());
    }

    @Test
    void handle_openWithValidFixture_returnsClassCount() throws Exception {
        java.nio.file.Path fixtureJar = TestFixtureBuilder.buildJar();
        String request = "{\"id\":1,\"method\":\"open\",\"params\":{\"apk\":\"" + fixtureJar.toString() + "\"}}";
        JsonObject response = sendAndReceive(request);

        assertNotNull(response);
        assertTrue(response.has("id"));
        assertEquals(1, response.getAsJsonPrimitive("id").getAsInt());
        assertTrue(response.has("params"));
        JsonObject params = response.getAsJsonObject("params");
        assertTrue(params.has("classCount"));
        int classCount = params.getAsJsonPrimitive("classCount").getAsInt();
        assertTrue(classCount >= 2);
    }

    @Test
    void handle_openWithMissingFile_returnsInternalError() throws Exception {
        String request = "{\"id\":1,\"method\":\"open\",\"params\":{\"apk\":\"/nonexistent/missing.jar\"}}";
        JsonObject response = sendAndReceive(request);

        assertNotNull(response);
        assertTrue(response.has("error"));
        JsonObject error = response.getAsJsonObject("error");
        assertEquals("internal_error", error.getAsJsonPrimitive("code").getAsString());
    }

    @Test
    void handle_blankLines_producesNoResponse() throws Exception {
        // Multiple blank lines followed by EOF
        System.setIn(new ByteArrayInputStream("\n  \n\n".getBytes(StandardCharsets.UTF_8)));
        System.setOut(testOut);

        RpcDispatch dispatcher = new RpcDispatch(executor);
        dispatcher.run();

        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);

        String output = capturedOutput.toString(StandardCharsets.UTF_8).trim();
        assertTrue(output.isEmpty(), "Blank lines should produce no response");
    }
}

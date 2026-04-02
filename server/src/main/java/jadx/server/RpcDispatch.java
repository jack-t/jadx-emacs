package jadx.server;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * JSON-RPC request dispatcher.
 *
 * Reads newline-delimited JSON from stdin, parses requests,
 * routes them to handlers, and writes responses to stdout.
 */
public class RpcDispatch {

    private static final Gson gson = new Gson();
    private final ExecutorService executor;
    private final ProjectManager projectManager;
    private final Map<String, RpcHandler> handlers;

    public RpcDispatch(ExecutorService executor) {
        this.executor = executor;
        this.projectManager = new ProjectManager();
        this.handlers = new HashMap<>();
        registerHandlers();
    }

    private void registerHandlers() {
        // Handlers will be added here:
        // handlers.put("open", new OpenHandler(projectManager));
        // handlers.put("classList", new ClassListHandler(projectManager));
        // handlers.put("decompile", new DecompileHandler(projectManager));
        // handlers.put("rename", new RenameHandler(projectManager));
        // handlers.put("close", new CloseHandler(projectManager));
    }

    /**
     * Main loop: read JSON-RPC requests from stdin, dispatch, and write responses.
     */
    public void run() throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(System.in))) {

            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    handleMessage(line);
                }
            }
        } finally {
            projectManager.closeAll();
        }
    }

    private void handleMessage(String jsonLine) {
        try {
            JsonObject request = JsonParser.parseString(jsonLine)
                    .getAsJsonObject();

            JsonElement idEl = request.get("id");
            String method = request.getAsJsonPrimitive("method")
                    .getAsString();
            JsonObject params = request.getAsJsonObject("params");

            if (idEl != null) {
                // Regular request with response expected
                long id = idEl.getAsLong();
                executor.submit(() -> dispatchRequest(id, method, params));
            } else {
                // Notification (no response expected)
                executor.submit(() -> dispatchNotification(method, params));
            }
        } catch (Exception e) {
            System.err.println("[jadx-server] error parsing message: " + e.getMessage());
        }
    }

    private void dispatchRequest(long id, String method, JsonObject params) {
        try {
            RpcHandler handler = handlers.get(method);
            if (handler == null) {
                sendError(id, "method_not_found", "Method not implemented: " + method);
            } else {
                JsonObject result = handler.handle(params);
                sendResponse(id, result);
            }
        } catch (Exception e) {
            System.err.println("[jadx-server] error in handler: " + e.getMessage());
            e.printStackTrace(System.err);
            sendError(id, "internal_error", e.getMessage());
        }
    }

    private void dispatchNotification(String method, JsonObject params) {
        // Notifications are fire-and-forget
        // (Used for progress updates, not yet fully implemented)
    }

    private void sendResponse(long id, JsonObject result) {
        JsonObject response = new JsonObject();
        response.addProperty("id", id);
        response.add("params", result);
        synchronized (System.out) {
            System.out.println(gson.toJson(response));
            System.out.flush();
        }
    }

    private void sendError(long id, String code, String message) {
        JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);

        JsonObject response = new JsonObject();
        response.addProperty("id", id);
        response.add("error", error);

        synchronized (System.out) {
            System.out.println(gson.toJson(response));
            System.out.flush();
        }
    }

    private void sendNotification(String notification, JsonObject params) {
        JsonObject msg = new JsonObject();
        msg.addProperty("notification", notification);
        msg.add("params", params);

        synchronized (System.out) {
            System.out.println(gson.toJson(msg));
            System.out.flush();
        }
    }
}

/**
 * Marker interface for RPC request handlers.
 */
interface RpcHandler {
    JsonObject handle(JsonObject params) throws Exception;
}

package dev.townsend.handlers;
import com.google.gson.JsonObject;
import jadx.server.ProjectManager;
import jadx.server.RpcHandler;

/**
 * Handler for the 'close' RPC method.
 *
 * Closes and unloads an APK, freeing its resources.
 */
public class CloseHandler implements RpcHandler {

    private final ProjectManager projectManager;

    public CloseHandler(ProjectManager projectManager) {
        this.projectManager = projectManager;
    }

    public JsonObject handle(JsonObject params) throws Exception {
        String apkPath = params.getAsJsonPrimitive("apk")
                .getAsString();

        projectManager.close(apkPath);

        return new JsonObject(); // empty response
    }
}

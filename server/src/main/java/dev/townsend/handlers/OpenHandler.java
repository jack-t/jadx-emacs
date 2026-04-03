package dev.townsend.handlers;

import com.google.gson.JsonObject;
import dev.townsend.ProjectManager;
import dev.townsend.RpcHandler;

/**
 * Handler for the 'open' RPC method.
 *
 * Opens an APK and triggers initial class loading.
 */
public class OpenHandler implements RpcHandler {

    private final ProjectManager projectManager;

    public OpenHandler(ProjectManager projectManager) {
        this.projectManager = projectManager;
    }

    public JsonObject handle(JsonObject params) throws Exception {
        String apkPath = params.getAsJsonPrimitive("apk")
                .getAsString();

        var jadx = projectManager.load(apkPath);
        int classCount = jadx.getClasses().size();

        JsonObject result = new JsonObject();
        result.addProperty("classCount", classCount);
        return result;
    }
}

package dev.townsend.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import jadx.api.JavaClass;
import dev.townsend.ProjectManager;
import dev.townsend.RpcHandler;

/**
 * Handler for the 'classList' RPC method.
 *
 * Returns a list of all classes in the APK without decompiling them.
 */
public class ClassListHandler implements RpcHandler {

    private final ProjectManager projectManager;

    public ClassListHandler(ProjectManager projectManager) {
        this.projectManager = projectManager;
    }

    public JsonObject handle(JsonObject params) throws Exception {
        String apkPath = params.getAsJsonPrimitive("apk")
                .getAsString();

        var jadx = projectManager.get(apkPath);
        if (jadx == null) {
            throw new IllegalArgumentException("APK not loaded: " + apkPath);
        }

        JsonArray classes = new JsonArray();
        for (JavaClass cls : jadx.getClasses()) {
            JsonObject classDesc = new JsonObject();
            classDesc.addProperty("name", cls.getFullName());
            classDesc.addProperty("pkg", cls.getPackage());
            classDesc.addProperty("isInner", cls.isInner());
            classes.add(classDesc);
        }

        JsonObject result = new JsonObject();
        result.add("classes", classes);
        return result;
    }
}

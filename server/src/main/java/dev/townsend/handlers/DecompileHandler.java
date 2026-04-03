package dev.townsend.handlers;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import jadx.api.JavaClass;
import dev.townsend.ProjectManager;

/**
 * Handler for the 'decompile' RPC method.
 *
 * Decompiles a single class on demand and returns the source code
 * along with code annotations for navigation.
 */
public class DecompileHandler {

    private final ProjectManager projectManager;

    public DecompileHandler(ProjectManager projectManager) {
        this.projectManager = projectManager;
    }

    public JsonObject handle(JsonObject params) throws Exception {
        String apkPath = params.getAsJsonPrimitive("apk")
                .getAsString();
        String className = params.getAsJsonPrimitive("className")
                .getAsString();

        var jadx = projectManager.get(apkPath);
        if (jadx == null) {
            throw new IllegalArgumentException("APK not loaded: " + apkPath);
        }

        JavaClass cls = jadx.getClasses()
                .stream()
                .filter(c -> c.getFullName().equals(className))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Class not found: " + className));

        String code = cls.getCode();

        // TODO: extract code annotations from ICodeInfo
        // For now, return an empty annotations object
        JsonObject annotations = new JsonObject();

        JsonObject result = new JsonObject();
        result.addProperty("code", code);
        result.add("annotations", annotations);
        return result;
    }
}

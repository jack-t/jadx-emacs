package dev.townsend.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.townsend.ProjectManager;

/**
 * Handler for the 'rename' RPC method.
 *
 * Renames a symbol (class, method, or field) and updates the Enigma
 * mapping directory. Returns the list of affected classes.
 */
public class RenameHandler {

    private final ProjectManager projectManager;

    public RenameHandler(ProjectManager projectManager) {
        this.projectManager = projectManager;
    }

    public JsonObject handle(JsonObject params) throws Exception {
        String apkPath = params.getAsJsonPrimitive("apk")
                .getAsString();
        String oldName = params.getAsJsonPrimitive("oldName")
                .getAsString();
        String newName = params.getAsJsonPrimitive("newName")
                .getAsString();
        String nodeType = params.getAsJsonPrimitive("nodeType")
                .getAsString();

        // TODO: implement rename logic
        // 1. Write/update Enigma mapping directory
        // 2. Reload mapping in JadxDecompiler
        // 3. Determine affected classes
        // 4. Re-decompile affected classes
        // 5. Return affected class names

        JsonArray affectedClasses = new JsonArray();

        JsonObject result = new JsonObject();
        result.add("affectedClasses", affectedClasses);
        return result;
    }
}

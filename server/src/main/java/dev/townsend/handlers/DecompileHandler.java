package dev.townsend.handlers;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.townsend.RpcHandler;
import jadx.api.ICodeInfo;
import jadx.api.JavaClass;
import jadx.api.JavaField;
import jadx.api.JavaMethod;
import jadx.api.JavaNode;
import jadx.api.metadata.ICodeAnnotation;
import jadx.api.metadata.ICodeNodeRef;
import dev.townsend.ProjectManager;
import java.util.Map;

/**
 * Handler for the 'decompile' RPC method.
 *
 * Decompiles a single class on demand and returns the source code
 * along with code annotations for navigation.
 */
public class DecompileHandler implements RpcHandler {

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

        ICodeInfo codeInfo = cls.getCodeInfo();
        String code = codeInfo.getCodeStr();

        JsonArray annotations = new JsonArray();
        if (codeInfo.hasMetadata()) {
            for (Map.Entry<Integer, ICodeAnnotation> entry : codeInfo.getCodeMetadata().getAsMap().entrySet()) {
                int offset = entry.getKey();
                ICodeAnnotation ann = entry.getValue();
                ICodeAnnotation.AnnType type = ann.getAnnType();
                if (type != ICodeAnnotation.AnnType.CLASS
                        && type != ICodeAnnotation.AnnType.METHOD
                        && type != ICodeAnnotation.AnnType.FIELD) {
                    continue;
                }
                JavaNode node = jadx.getJavaNodeByRef((ICodeNodeRef) ann);
                if (node == null) {
                    continue;
                }

                // Each annotation describes a point in the buffer. It could be a variable reference, a method call, the name of a class.
                // In any event, the annotation describes how to get to that thing, which is called the "target".

                JsonObject obj = new JsonObject();
                obj.addProperty("offset", offset);
                obj.add("def", assembleAnnotation(cls, node));
                // what do we need to assemble the tooltip?

                if (node instanceof JavaClass) {
                    obj.addProperty("type", "class");
                } else if (node instanceof JavaMethod) {
                    obj.addProperty("type", "method");
                } else if (node instanceof JavaField) {
                    obj.addProperty("type", "field");
                } else {
                    continue;
                }
                annotations.add(obj);
            }
        }

        JsonObject result = new JsonObject();
        result.addProperty("code", code);
        result.add("annotations", annotations);
        return result;
    }

    private JsonObject assembleAnnotation(JavaClass parent, JavaNode node) {
        JavaClass declClass = node.getDeclaringClass();
        // how do we determine whether this class is "in" the parent class?

        if (node instanceof JavaClass) {

        } else if (node instanceof JavaField) {

        } else if (node instanceof JavaMethod) {

        } else {
            throw new IllegalArgumentException("Can't create annotation for this node");
        }
        return null;
    }
}

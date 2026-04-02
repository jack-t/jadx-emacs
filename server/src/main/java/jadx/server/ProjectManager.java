package jadx.server;

import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

/**
 * Manages loaded JadxDecompiler instances, keyed by APK path.
 *
 * In the MVP, typically one APK is loaded at a time, but the structure
 * supports multiple APKs for future work.
 */
public class ProjectManager {

    private final Map<String, JadxDecompiler> projects = new HashMap<>();

    /**
     * Load an APK and return a JadxDecompiler instance.
     *
     * @param apkPath absolute path to the APK file
     * @return JadxDecompiler instance for the APK
     * @throws IllegalArgumentException if the file does not exist
     * @throws Exception if decompilation setup fails
     */
    public JadxDecompiler load(String apkPath) throws Exception {
        if (projects.containsKey(apkPath)) {
            return projects.get(apkPath);
        }

        Path path = Paths.get(apkPath);
        if (!path.toFile().exists()) {
            throw new IllegalArgumentException("File not found: " + apkPath);
        }

        JadxArgs args = new JadxArgs();
        args.setInputFiles(path.toFile());
        // Set up mappings directory alongside the APK
        Path mappingsDir = path.getParent()
                .resolve(path.getFileName().toString().replaceFirst("\\.apk$", ".mappings"));
        args.setMapFS(true); // Memory-map large files

        JadxDecompiler jadx = new JadxDecompiler(args);
        jadx.load();

        projects.put(apkPath, jadx);
        return jadx;
    }

    /**
     * Get a loaded JadxDecompiler instance.
     *
     * @param apkPath absolute path to the APK file
     * @return JadxDecompiler instance, or null if not loaded
     */
    public JadxDecompiler get(String apkPath) {
        return projects.get(apkPath);
    }

    /**
     * Close and unload an APK.
     *
     * @param apkPath absolute path to the APK file
     */
    public void close(String apkPath) {
        JadxDecompiler jadx = projects.remove(apkPath);
        if (jadx != null) {
            jadx.close();
        }
    }

    /**
     * Close and unload all loaded APKs.
     */
    public void closeAll() {
        for (JadxDecompiler jadx : projects.values()) {
            try {
                jadx.close();
            } catch (Exception e) {
                System.err.println("Error closing jadx: " + e.getMessage());
            }
        }
        projects.clear();
    }
}

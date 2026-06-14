package dev.townsend;
import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages loaded JadxDecompiler instances, keyed by APK path.
 *
 * In the MVP, typically one APK is loaded at a time, but the structure
 * supports multiple APKs for future work.
 */
public class ProjectManager {

    private final Map<String, JadxDecompiler> projects = new HashMap<>();

    private Path canonicalize(String apkPath) {
        Path path = Paths.get(apkPath).toAbsolutePath();
        if (!path.toFile().exists()) {
            throw new IllegalArgumentException("File not found: " + apkPath);
        }
        return path;
    }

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

        Path path = canonicalize(apkPath);

        JadxArgs args = new JadxArgs();
        args.setInputFiles(List.of(path.toFile()));

        JadxDecompiler jadx = new JadxDecompiler(args);
        jadx.load();

        projects.put(path.toString(), jadx);
        return jadx;
    }

    /**
     * Get a loaded JadxDecompiler instance.
     *
     * @param apkPath absolute path to the APK file
     * @return JadxDecompiler instance, or null if not loaded
     */
    public JadxDecompiler get(String apkPath) {
        return projects.get(canonicalize(apkPath).toString());
    }

    /**
     * Close and unload an APK.
     *
     * @param apkPath absolute path to the APK file
     */
    public void close(String apkPath) {
        JadxDecompiler jadx = projects.remove(canonicalize(apkPath).toString());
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

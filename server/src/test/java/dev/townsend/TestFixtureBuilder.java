package dev.townsend;

import javax.tools.*;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

public class TestFixtureBuilder {

    public static final String CLASS_GREETER   = "com.example.Greeter";
    public static final String CLASS_MATHUTILS = "com.example.MathUtils";

    private static final String GREETER_SRC =
        "package com.example;\n" +
        "public class Greeter {\n" +
        "    private final String name;\n" +
        "    public Greeter(String name) { this.name = name; }\n" +
        "    public String greet() { return \"Hello, \" + name + \"!\"; }\n" +
        "}\n";

    private static final String MATHUTILS_SRC =
        "package com.example;\n" +
        "public class MathUtils {\n" +
        "    public static int add(int a, int b) { return a + b; }\n" +
        "    public static int multiply(int a, int b) { return a * b; }\n" +
        "}\n";

    public static Path buildJar() throws Exception {
        Path tmpDir = Files.createTempDirectory("jadx-test-fixture-");
        tmpDir.toFile().deleteOnExit();

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException(
            "No system Java compiler. Tests must run on a JDK.");

        Path classOutputDir = tmpDir.resolve("classes");
        Files.createDirectories(classOutputDir);

        List<JavaFileObject> sources = List.of(
            sourceObject("com/example/Greeter.java",   GREETER_SRC),
            sourceObject("com/example/MathUtils.java", MATHUTILS_SRC)
        );

        try (StandardJavaFileManager fm = compiler.getStandardFileManager(null, null, null)) {
            fm.setLocation(StandardLocation.CLASS_OUTPUT, List.of(classOutputDir.toFile()));
            boolean ok = compiler.getTask(null, fm, null, null, null, sources).call();
            if (!ok) throw new RuntimeException("Fixture compilation failed");
        }

        Path jarPath = tmpDir.resolve("fixture.jar");
        try (JarOutputStream jos = new JarOutputStream(
                new FileOutputStream(jarPath.toFile()), new Manifest())) {
            Files.walk(classOutputDir)
                 .filter(p -> p.toString().endsWith(".class"))
                 .forEach(f -> {
                     String entry = classOutputDir.relativize(f)
                                      .toString().replace(File.separatorChar, '/');
                     try {
                         jos.putNextEntry(new JarEntry(entry));
                         Files.copy(f, jos);
                         jos.closeEntry();
                     } catch (IOException e) { throw new UncheckedIOException(e); }
                 });
        }
        return jarPath;
    }

    private static JavaFileObject sourceObject(String path, String src) {
        return new SimpleJavaFileObject(URI.create("string:///" + path), JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean i) { return src; }
        };
    }
}

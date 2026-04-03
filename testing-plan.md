# Testing Plan for jadx-emacs

## Context

jadx-emacs has no tests despite having a meaningful body of code (Java server + Emacs client). The goal is to add a test suite that:
- Runs fully headlessly (no interactive Emacs, no display, no pre-existing APK)
- Produces output that is convincing and readable to a human reviewer
- Covers the meaningful behavior, not just wiring

The project is split: a Java server (Gradle, JUnit 5 already in `build.gradle.kts`) and an Emacs Lisp client. Tests are needed for both sides.

## Architecture of the test suite

Four layers, from most isolated to most integrated:

1. **Java unit tests** — test individual classes with a programmatically-built fixture JAR
2. **Java integration test** — spawn the fat JAR as a subprocess, exchange real JSONL, assert responses
3. **Emacs ERT tests** — run via `emacs --batch`, test pure-logic functions that have no UI dependency

---

## Part 1: Test Fixture

**Problem**: Tests need a real JAR/APK that jadx-core can load, with known, predictable class names.  
**Solution**: `TestFixtureBuilder.java` uses `javax.tools.JavaCompiler` (available in any JDK) to compile two small source strings to `.class` files in a temp dir, then packages them into a JAR. No pre-built binaries, no network access.

**Fixed class names** (used as string constants in assertions):
- `com.example.Greeter` — has a `greet()` method returning a String
- `com.example.MathUtils` — has static `add(int, int)` and `multiply(int, int)`

**File**: `server/src/test/java/dev/townsend/TestFixtureBuilder.java`

```java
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
```

---

## Part 2: Java Unit Tests

All in `server/src/test/java/dev/townsend/`.

### 2a. `ProjectManagerTest.java`

Tests: `load`, `get`, `close`, `closeAll`. Key assertions:
- `load(fixtureJar)` returns a decompiler whose `getClasses()` contains both known class names
- Second `load()` returns the same (cached) instance
- `get()` returns null before load, non-null after
- `load("/missing.jar")` throws `IllegalArgumentException` with message containing "File not found"
- `close()` removes the instance; `get()` returns null afterward
- `close()` on an unloaded path does not throw
- `closeAll()` clears all projects

### 2b. `handlers/OpenHandlerTest.java`

Tests `new OpenHandler(pm).handle(params)`:
- Valid JAR → response has `classCount` ≥ 2
- Missing file → throws `Exception`

### 2c. `handlers/ClassListHandlerTest.java`

Pre-loads the fixture, then tests `new ClassListHandler(pm).handle(params)`:
- Response has `classes` array containing objects with `name`, `pkg`, `isInner` fields
- Array contains entries where `name` equals `CLASS_GREETER` and `CLASS_MATHUTILS`
- Calling with an unloaded APK path → throws `IllegalArgumentException`

### 2d. `handlers/DecompileHandlerTest.java`

Note: `DecompileHandler` does NOT implement `RpcHandler` and is NOT registered in `RpcDispatch`. Its `handle(JsonObject)` method is tested directly.

- Decompile `CLASS_GREETER` → response has `code` (string containing "Greeter" or "greet") and `annotations` array
- Decompile `CLASS_MATHUTILS` → code contains "add" or "multiply"
- Unloaded APK path → throws `IllegalArgumentException`
- Unknown class name → throws `IllegalArgumentException`

### 2e. `handlers/CloseHandlerTest.java`

- `handle(params)` returns an empty `JsonObject` (`entrySet().isEmpty()`)
- After `handle()`, `pm.get(fixtureJar)` returns null
- Calling `handle()` with an unloaded path does not throw

### 2f. `EnigmaMapperTest.java`

`EnigmaMapper` takes an APK path and derives the mapping dir as `{apk-basename}.mappings/`.

- Constructor with `fixture.jar` path → `getMappingsDir()` ends in `fixture.mappings`
- `load()` returns `false` when the directory does not exist
- `renameClass("old.Foo", "NewFoo")` creates the mappings directory on the filesystem
- Cleanup: use a `@TempDir` for the APK path so the test is self-contained

### 2g. `RpcDispatchTest.java`

`RpcDispatch.run()` reads from `System.in` and writes to `System.out`. Test approach:
1. `@BeforeEach`: save original `System.in`/`System.out`, replace with `ByteArrayInputStream`/captured `PrintStream`
2. `@AfterEach`: restore original streams, shut down executor

Helper method `sendAndReceive(jsonLine)`:
1. Install test `PrintStream` on `System.out`
2. Install `ByteArrayInputStream(jsonLine + "\n")` on `System.in`
3. Create `RpcDispatch(executor)`, call `dispatcher.run()` (returns on EOF)
4. `executor.shutdown()` + `executor.awaitTermination(10, TimeUnit.SECONDS)`
5. Parse first non-empty line of captured output as `JsonObject`

Tests:
- Unknown method → `{"id":1, "error":{"code":"method_not_found",...}}`
- `open` with missing file → response has `"error"` with `"internal_error"` code
- `open` with fixture JAR → response has `"params":{"classCount": N}` where N ≥ 2
- Blank/whitespace-only lines → no response written (no NPE)

---

## Part 3: Java Integration Test

**File**: `server/src/test/java/dev/townsend/ServerIntegrationTest.java`

This is the most human-readable test: it shows real JSONL flowing between processes.

**Design**:
- `@BeforeAll`: build fixture JAR; verify fat JAR exists at `build/libs/jadx-server-all.jar`; spawn server subprocess with `ProcessBuilder`; attach `PrintWriter` to its stdin and `BufferedReader` to its stdout; start a daemon thread to drain stderr
- `@AfterAll`: close stdin (causes `run()` to exit on EOF), wait for process to terminate
- Helper `sendRequest(id, method, params)`: writes one JSONL line to server stdin
- Helper `readResponseWithId(id)`: polls stdout with 30s timeout until a line with matching id arrives
- `@TestMethodOrder(OrderAnnotation)` ensures open → classList → unknown method → close runs in sequence

**Tests (with `System.out.println` to show I/O)**:

```
@Order(1) open_returnsClassCount_forFixtureJar
  Sent:     {"id":1,"method":"open","params":{"apk":"...fixture.jar"}}
  Received: {"id":1,"params":{"classCount":2}}
  Asserts:  classCount >= 2

@Order(2) classList_returnsKnownClasses_afterOpen
  Asserts:  classes array contains com.example.Greeter and com.example.MathUtils

@Order(3) unknownMethod_returnsMethodNotFoundError
  Asserts:  error.code == "method_not_found"

@Order(4) close_succeeds_andSubsequentClassListFails
  Asserts:  close returns no error; classList on same path now returns error
```

The `System.out.println("[integration] ...")` lines appear in the Gradle test output and HTML report, making the I/O visible to a human reviewer.

**Guard**: `assertTrue(serverJar.toFile().exists(), "Fat JAR not found. Run ./gradlew fatJar first.")` — fails immediately with actionable message if fat JAR is missing.

---

## Part 4: Emacs ERT Tests

Run via `emacs --batch --no-init-file --load FILE --eval '(ert-run-tests-batch-and-exit)'`.

### 4a. `test-jadx-server.el`

**File**: `test-jadx-server.el` (project root)

Loads `jadx-server.el` after stubbing `process-send-string` so requests don't blow up in batch mode.

Tests `jadx-server--filter` (JSONL accumulation):
- Complete line on first chunk → dispatched immediately
- Partial line → held in `jadx-server--input-buffer`, NOT dispatched
- Two partial chunks → dispatched when second completes the line
- Two complete lines in one chunk → two dispatches
- Blank/empty lines in chunk → not dispatched

Tests `jadx-server--handle-response` (callback dispatch):
- Matching id → callback invoked with params, then removed from hash-table
- Unknown id → returns nil, no error

Tests `jadx-server--handle-notification` (notification routing):
- Matching notification type → handler called with params
- Non-matching type → handler NOT called

Tests `jadx-server--next-id` (monotonic counter):
- Three consecutive calls return 1, 2, 3

### 4b. `test-jadx-nav.el`

**File**: `test-jadx-nav.el` (project root)

Stubs `jadx-server`, `jadx-mode`, and `jadx-open-class` to avoid loading interactive code, then loads `jadx-nav.el`.

`jadx-nav--render-tree` derives package from the class `:name` by splitting on "." (the `:pkg` field is unused — confirmed by reading the implementation). Test input: plists with just `:name`.

Helper: `(render-tree-to-string classes)` runs `jadx-nav--render-tree` in `(with-temp-buffer ...)` and returns the text.

Tests:
- Empty list → empty buffer
- Single class → package header at column 0, classname indented with two spaces (`^  Greeter`)
- Two classes same package → both classnames appear, one package header
- Classes in different packages → both package headers appear
- Packages sorted alphabetically → `com.alpha` before `org.zebra`
- Class line is indented (`^  Greeter`), package line is not (`^com.example`)

---

## Part 5: Verification

### Run all Java tests (unit + integration)

```bash
cd /home/jack/Documents/jadx-emacs/server
./gradlew fatJar test
```

`fatJar` must run before `test` because `ServerIntegrationTest` needs `build/libs/jadx-server-all.jar`.

Expected output:
```
dev.townsend.ProjectManagerTest > load_returnsDecompilerWithExpectedClasses() PASSED
dev.townsend.ProjectManagerTest > load_throwsIllegalArgumentException_whenFileNotFound() PASSED
...
dev.townsend.handlers.OpenHandlerTest > handle_returnsClassCount_greaterThanZero() PASSED
dev.townsend.handlers.ClassListHandlerTest > handle_returnsClassesArray_containingFixtureClasses() PASSED
dev.townsend.handlers.DecompileHandlerTest > handle_decompileGreeter_returnsCodeAndAnnotations() PASSED
...
dev.townsend.ServerIntegrationTest > open_returnsClassCount_forFixtureJar() PASSED
[integration] open response: {"id":1,"params":{"classCount":2}}
dev.townsend.ServerIntegrationTest > classList_returnsKnownClasses_afterOpen() PASSED
dev.townsend.ServerIntegrationTest > unknownMethod_returnsMethodNotFoundError() PASSED
dev.townsend.ServerIntegrationTest > close_succeeds_andSubsequentClassListFails() PASSED

BUILD SUCCESSFUL
~26 tests completed, 0 failed
```

HTML report: `server/build/reports/tests/test/index.html`

### Run Emacs ERT tests

```bash
cd /home/jack/Documents/jadx-emacs
emacs --batch --no-init-file --load test-jadx-server.el --eval '(ert-run-tests-batch-and-exit)'
emacs --batch --no-init-file --load test-jadx-nav.el    --eval '(ert-run-tests-batch-and-exit)'
```

Expected:
```
Running 11 tests (2026-04-03 ...)
   passed  1/11  jadx-server--filter/complete-line-is-dispatched
   ...
   passed  11/11 jadx-server--next-id/increments-monotonically
Ran 11 tests, 11 results as expected

Running 6 tests (2026-04-03 ...)
   passed  1/6  jadx-nav--render-tree/empty-list-produces-empty-buffer
   ...
   passed  6/6  jadx-nav--render-tree/package-line-is-not-indented
Ran 6 tests, 6 results as expected
```

---

## Files to Create

| File | Kind |
|------|------|
| `server/src/test/java/dev/townsend/TestFixtureBuilder.java` | Fixture helper |
| `server/src/test/java/dev/townsend/ProjectManagerTest.java` | Unit tests |
| `server/src/test/java/dev/townsend/EnigmaMapperTest.java` | Unit tests |
| `server/src/test/java/dev/townsend/RpcDispatchTest.java` | Unit tests |
| `server/src/test/java/dev/townsend/handlers/OpenHandlerTest.java` | Unit tests |
| `server/src/test/java/dev/townsend/handlers/ClassListHandlerTest.java` | Unit tests |
| `server/src/test/java/dev/townsend/handlers/DecompileHandlerTest.java` | Unit tests |
| `server/src/test/java/dev/townsend/handlers/CloseHandlerTest.java` | Unit tests |
| `server/src/test/java/dev/townsend/ServerIntegrationTest.java` | Integration test |
| `test-jadx-server.el` | Emacs ERT |
| `test-jadx-nav.el` | Emacs ERT |

No changes to production code or `build.gradle.kts` are needed.

## Known Caveats

- `DecompileHandler` is NOT wired into `RpcDispatch` (only `open`, `classList`, `close` are registered). Its handler test calls `handle()` directly — this is intentional.
- jadx-core may produce synthetic classes from the fixture JAR. All assertions use `>= 2` not `== 2`.
- `RpcDispatch` creates its own `ProjectManager` internally (no injection). The `open` dispatch test passes the fixture JAR path in the request params, which is how real clients use it.
- `jadx-nav--render-tree` ignores the `:pkg` plist key — it derives the package by splitting `:name` on ".". ERT tests only need `:name` in each class plist.

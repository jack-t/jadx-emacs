# jadx.el — Architecture & Design

This document describes the architecture of the `jadx.el` Emacs package and its
Java server component.

## Overview

`jadx.el` provides interactive decompilation of Java/Android APKs by delegating
work to a background Java process (`jadx-server`) that wraps the jadx-core API.

### Why a Server?

The jadx CLI tool is batch-oriented (decompile everything, exit). For an
interactive workflow, we need:

1. **Live class listing** without full decompilation (CLI always writes sources)
2. **Interactive symbol renaming** with persistent mappings
3. **Responsive navigation** with a long-lived loaded project
4. **Progress reporting** with structured updates

These demands are met by the jadx API (`jadx-core`), which allows incremental
operations on a loaded project in memory.

## Protocol

### Newline-Delimited JSON (JSONL)

The server reads/writes JSON objects, one per line (JSONL). This is simpler than
LSP's Content-Length framing and sufficient for our use case.

### Request Format

```json
{
  "id": 42,
  "method": "open",
  "params": {
    "apk": "/path/to/app.apk"
  }
}
```

### Response Format

Success:
```json
{
  "id": 42,
  "params": {
    "classCount": 1200
  }
}
```

Error:
```json
{
  "id": 42,
  "error": {
    "code": "invalid_apk",
    "message": "File not found: /path/to/app.apk"
  }
}
```

### Notification Format (Server → Emacs)

Progress updates (no `id`):
```json
{
  "notification": "progress",
  "params": {
    "phase": "loading",
    "done": 500,
    "total": 5000
  }
}
```

## RPC Methods

| Method | Params | Returns | Notes |
|--------|--------|---------|-------|
| `open` | `{apk}` | `{classCount}` | Load APK, return class count |
| `classList` | `{apk}` | `{classes: [{name, pkg, isInner}...]}` | Fast list without decompile |
| `decompile` | `{apk, className}` | `{code, annotations}` | Get decompiled source |
| `rename` | `{apk, oldName, newName, nodeType}` | `{affectedClasses}` | Rename symbol, return affected classes |
| `close` | `{apk}` | `{}` | Close and unload APK |

## File Layout

```
jadx-emacs/
├── README.md                  # User documentation
├── ARCHITECTURE.md            # This file
├── jadx.el                    # Package entry point, defcustoms
├── jadx-server.el             # Process + RPC client
├── jadx-mode.el               # Major mode for decompiled code
├── jadx-nav.el                # Class tree navigation
├── jadx-status.el             # Progress buffer
└── server/
    ├── build.gradle.kts       # Gradle build config
    ├── settings.gradle.kts    # Gradle settings (if multi-project)
    └── src/main/java/jadx/server/
        ├── Main.java          # Entry point, main loop
        ├── RpcDispatch.java   # JSONL parsing, method routing
        ├── ProjectManager.java # Holds JadxDecompiler instances
        ├── EnigmaMapper.java  # Read/write Enigma mappings
        └── handlers/
            ├── OpenHandler.java
            ├── ClassListHandler.java
            ├── DecompileHandler.java
            ├── RenameHandler.java
            └── CloseHandler.java
```

## Emacs Components

### jadx-server.el

Manages the subprocess and RPC protocol:

- **`jadx-server-start`**: Spawn the JAR process
- **`jadx-server-stop`**: Terminate and clean up
- **`jadx-server-*` functions**: Async RPC calls (e.g., `jadx-server-open`)
- **Process filter**: Accumulate input, parse JSONL, dispatch responses
- **Callback table**: Map request IDs to handler functions

All RPC calls are asynchronous; callbacks are invoked when responses arrive.

### jadx-mode.el

Read-only major mode for decompiled source:

- Derives from `java-mode` (syntax highlighting)
- Buffer-local variables: `jadx-mode--apk-path`, `jadx-mode--class-name`, `jadx-mode--annotations`
- Commands:
  - `M-.` → `jadx-goto-definition`: Navigate via symbol annotations
  - `n` → `jadx-rename-at-point`: Rename symbol (TODO)
  - `g` → `jadx-refresh-buffer`: Re-decompile class
  - `q` → `bury-buffer`

### jadx-nav.el

Class tree browser:

- **`jadx-open` command**: Prompt for APK, send `open` RPC, display class tree
- **Class tree buffer**: outline-mode with package hierarchy
- **RET on class**: Send `decompile` RPC, open in jadx-mode

### jadx-status.el

Progress indicator buffer:

- Subscribes to `progress` notifications from server
- Renders current phase + progress bar
- Logs completed operations
- Does not steal focus (updates in place)

## Java Server Components

### Main.java

Entry point:

```
java -Xmx4g -jar jadx-server-all.jar < /dev/null > /dev/null 2> /tmp/jadx-server.log
```

Starts the RpcDispatch loop.

### RpcDispatch.java

Main event loop:

1. Read line from stdin
2. Parse as JSON-RPC request
3. Look up handler by method name
4. Submit to executor pool
5. Invoke handler, catch exceptions
6. Write response to stdout

Handlers are registered in the constructor. Responses are synchronized to prevent
interleaved output.

### ProjectManager.java

Holds JadxDecompiler instances keyed by APK path:

- **`load(apkPath)`**: Create JadxDecompiler, call load(), cache it
- **`get(apkPath)`**: Retrieve cached instance
- **`close(apkPath)`**: Close and remove from cache
- **`closeAll()`**: Cleanup on shutdown

### Handlers

Each handler is a class implementing the `RpcHandler` interface:

```java
interface RpcHandler {
    JsonObject handle(JsonObject params) throws Exception;
}
```

They are invoked in a thread pool (4 threads default).

#### OpenHandler
- Validates APK path exists
- Calls `JadxDecompiler.load()` (slow for large APKs; emits progress notifications)
- Returns class count

#### ClassListHandler
- Calls `jadx.getClasses()` (fast; no decompile)
- Maps each JavaClass to a descriptor JSON object
- Returns array of descriptors

#### DecompileHandler
- Looks up JavaClass by name
- Calls `cls.getCode()`
- Extracts code annotations (TODO: full implementation)
- Returns code + annotations

#### RenameHandler
- Updates Enigma mapping directory
- Possibly reloads JadxDecompiler (TODO: investigate live reload)
- Determines affected classes
- Re-decompiles affected classes
- Returns list of affected class names

#### CloseHandler
- Calls `projectManager.close(apkPath)`
- Returns empty response

### EnigmaMapper.java

Manages Enigma-format deobfuscation mappings:

- Mapping directory: `app.apk.mappings/`
- One `.mapping` file per top-level class
- Directory structure mirrors package hierarchy

Provides methods:

- **`renameClass(oldName, newName)`**: Write class mapping
- **`renameMethod(className, oldName, newName)`**: Write method mapping
- **`renameField(className, oldName, newName)`**: Write field mapping
- **`load()`**: Load existing mappings (TODO)

## Caching

### Emacs-side

| Data | Storage | Invalidation |
|------|---------|--------------|
| Class list | Alist in jadx-nav | On `open` |
| Decompiled code | Buffer contents | On rename (server returns affected classes) |
| Annotations | Buffer-local variable | With buffer |

### Server-side

- jadx caches decompiled code internally (in JavaClass)
- After a rename, affected classes are marked for re-decompilation
- (TODO: investigate `cls.reload()` vs full re-load)

## Error Handling

### Server Errors

Responses with `error` field:

```json
{
  "id": 42,
  "error": {
    "code": "class_not_found",
    "message": "No class: com.example.Foo"
  }
}
```

Emacs displays error via `message` and optionally logs to status buffer.

### Process Errors

Server process crashes detected via sentinel. Offers to restart.

## Performance Considerations

### Latency

- **APK load**: Seconds (parsed once per `open`)
- **Class list**: Instant (cached in jadx)
- **Decompile single class**: 100ms–2s (depends on size)
- **Rename with re-decompile**: Seconds (affected classes re-generated)

### Memory

- Server process: 2–4 GB (configurable via `jadx-server-jvm-args`)
- Emacs process: Unaffected (subprocess isolation)

### Responsiveness

All RPC calls are async. Emacs UI never blocks on server.

Progress notifications keep user informed during long ops.

## Future Enhancements

### Not in MVP

- **Xref (find-references)**: Deferred. Would require cross-reference index.
- **Resources**: No AndroidManifest.xml decoding, resource browsing.
- **Multiple APKs**: Protocol supports it; implementation deferred.
- **Watchdog refactoring**: Only basic rename → re-decompile for now.

### Migration Path

The JSONL protocol is extensible. New methods can be added without breaking
existing clients.

## Testing Strategy

### Unit Tests (Java)

- Handler unit tests: mock ProjectManager
- Enigma mapper tests: file I/O, format parsing
- RPC dispatch tests: JSON parsing, error responses

### Integration Tests (Emacs)

- `jadx-server-start` + `jadx-server-open` against test APK
- Navigation: class tree → decompiled code
- Symbol rename (once implemented)

### Manual Testing

- Small APK (10–100 classes): full workflow
- Large APK (30k+ classes): responsiveness, memory usage
- Error cases: missing file, invalid class, server crash

## Known Risks

**Risk: Live mapping reload not supported in jadx.**

If `JadxDecompiler` can't pick up mapping changes without a full re-create,
rename operations will re-load the entire APK (slow but correct).

*Mitigation*: Investigate `jadx.reloadPasses()` or class invalidation APIs.
For MVP, document the latency. Accept it as acceptable for renames (infrequent).

**Risk: Code annotations insufficient for navigation.**

If jadx's `ICodeInfo` doesn't expose enough detail, fallback to heuristic:
extract fully-qualified name from identifiers + imports list.

*Mitigation*: Implement robust identifier parsing. Test against obfuscated APKs.

**Risk: Large APK memory usage.**

Server's memory footprint may be 4+ GB. Emacs is unaffected (separate process).

*Mitigation*: Expose JVM args as customization. Document requirements.
Monitor and optimize if needed.

# Milestone 1: Load & List — Implementation Plan
 
## Context
 
The project is `jadx.el`, an Emacs package for interactive Java/Android APK decompilation. It consists of an Emacs Lisp frontend and a Java backend server communicating over JSONL (newline-delimited JSON) on stdin/stdout.
 
Milestone 1's goal is **"Load & List"**: a user can run `M-x jadx-open`, select an APK, and see a class tree browser. The skeleton/scaffolding was committed, but the code is not yet functional. The critical blockers are:
 
1. The `RpcHandler` interface is package-private in `RpcDispatch.java` (package `jadx.server`) and is inaccessible to handlers in `jadx.server.handlers`
2. Handler registrations in `RpcDispatch.registerHandlers()` are commented out
3. Emacs-side JSON parsing uses `plist-get` against alists (incompatible)
 
## Critical Files
 
- `server/src/main/java/jadx/server/RpcDispatch.java` — dispatcher, handler registration
- `server/src/main/java/jadx/server/ProjectManager.java` — JadxDecompiler lifecycle
- `server/src/main/java/jadx/server/handlers/OpenHandler.java` — `open` method
- `server/src/main/java/jadx/server/handlers/ClassListHandler.java` — `classList` method
- `server/src/main/java/jadx/server/handlers/CloseHandler.java` — `close` method
- `jadx-server.el` — process management and RPC client
- `jadx-nav.el` — class tree browser
 
## Implementation Steps
 
### 1. Extract `RpcHandler` into its own file
 
Create `server/src/main/java/jadx/server/RpcHandler.java`:
 
```java
package jadx.server;
 
import com.google.gson.JsonObject;
 
public interface RpcHandler {
    JsonObject handle(JsonObject params) throws Exception;
}
```
 
Remove the duplicate `interface RpcHandler` block at the bottom of `RpcDispatch.java` (lines 143–148).
 
### 2. Make handlers implement `RpcHandler`
 
In each handler, add `import jadx.server.RpcHandler;` and change the class declaration:
 
- `OpenHandler.java`: `public class OpenHandler implements RpcHandler`
- `ClassListHandler.java`: `public class ClassListHandler implements RpcHandler`
- `CloseHandler.java`: `public class CloseHandler implements RpcHandler`
 
### 3. Register handlers in `RpcDispatch`
 
In `RpcDispatch.java`, add imports for the three handlers and uncomment the registrations in `registerHandlers()`:
 
```java
import jadx.server.handlers.OpenHandler;
import jadx.server.handlers.ClassListHandler;
import jadx.server.handlers.CloseHandler;
```
 
```java
private void registerHandlers() {
    handlers.put("open", new OpenHandler(projectManager));
    handlers.put("classList", new ClassListHandler(projectManager));
    handlers.put("close", new CloseHandler(projectManager));
}
```
 
### 4. Fix `ProjectManager.java`
 
Remove the unused `mappingsDir` local variable (lines 42–44). The `args.setMapFS(true)` call is likely not a valid jadx 1.4.7 API — remove it. The minimal working setup is:
 
```java
JadxArgs args = new JadxArgs();
args.setInputFiles(path.toFile());
JadxDecompiler jadx = new JadxDecompiler(args);
jadx.load();
```
 
### 5. Fix JSON parsing in `jadx-server.el`
 
`json-read-from-string` returns an alist (keys are unquoted symbols like `id`, `notification`, `params`). The current code uses `plist-get` with keyword symbols (`:id`, etc.), which does not work.
 
Replace `json-read-from-string` with `json-parse-string` (available since Emacs 27.1) configured for plist output:
 
In `jadx-server--handle-message`, change:
```elisp
(let* ((msg (json-read-from-string json-line))
```
to:
```elisp
(let* ((msg (json-parse-string json-line :object-type 'plist
                                         :array-type 'list))
```
 
This makes `(plist-get msg :id)`, `(plist-get msg :notification)`, etc. work correctly throughout the file, including in `jadx-server--handle-response` and `jadx-server--handle-notification`.
 
### 6. Fix `jadx-nav.el` class list rendering
 
`jadx-nav--render-tree` accesses `(plist-get cls :name)` from classes returned by the server. With the fix in step 5, `json-parse-string` with `:object-type 'plist` and `:array-type 'list` will return a list of plists — this is exactly what `jadx-nav--render-tree` and `jadx-nav-open-class` already expect. No changes needed here beyond step 5.
 
Also check `jadx-nav-show`: `(plist-get result :classes)` will work correctly after step 5.
 
### 7. Build the JAR
 
```bash
cd server
./gradlew shadowJar
```
 
Expected output: `server/build/libs/jadx-server-all.jar`
 
### 8. Update README
 
Change the Milestone 1 status from `✓ (Skeleton)` to `✓` in `README.md`.
 
## Verification
 
**End-to-end smoke test (manual):**
 
1. Build: `cd server && ./gradlew shadowJar` — should succeed with no errors
2. Start server manually and send a test `open` request:
   ```bash
   echo '{"id":1,"method":"open","params":{"apk":"/path/to/test.apk"}}' | \
     java -jar server/build/libs/jadx-server-all.jar
   ```
   Expect: `{"id":1,"params":{"classCount":<N>}}`
3. Send a `classList` request and confirm it returns `{"id":2,"params":{"classes":[...]}}`
4. In Emacs: `M-x jadx-open`, select a small APK — the `*jadx: <name>*` class browser should appear
5. Navigate to a class and press RET — `jadx-open-class` is called (decompile is Milestone 2, so it may show an error, but the RPC call should be sent)
 
**Build-time check:** `./gradlew build` should compile all Java without errors.

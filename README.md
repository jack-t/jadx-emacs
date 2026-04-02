# jadx.el — Interactive Java Decompiler for Emacs

`jadx.el` is an Emacs package providing interactive decompilation of Java/Android APKs using the
[jadx](https://github.com/skylot/jadx) decompiler.

## Features

- **Class browser**: Navigate APK class hierarchies organized by package.
- **Source viewer**: View decompiled Java source with syntax highlighting.
- **Go-to-definition**: Jump between classes via symbol references.
- **Symbol rename** (planned): Rename classes, methods, and fields interactively.
- **Progress feedback**: Real-time status of APK loading and decompilation.

## Architecture

`jadx.el` consists of:

1. **Emacs package** (`*.el` files): UI, navigation, and RPC client.
2. **Java server** (`server/` Gradle project): Long-lived JVM process managing jadx decompilation.

The two communicate via newline-delimited JSON (JSONL) on stdin/stdout, similar to LSP.

## Getting Started

### Build the Server

```bash
cd server/
./gradlew shadowJar
```

This produces `build/libs/jadx-server-all.jar`.

### Install the Emacs Package

Clone this repository and add it to your Emacs `load-path`:

```elisp
(add-to-list 'load-path "/path/to/jadx-emacs")
(require 'jadx)
```

Or use your preferred package manager (setup pending).

### Open an APK

```
M-x jadx-open
```

Select an APK or DEX file. The server will load it and display the class tree.
Navigate to any class and press RET to view its decompiled source.

## Usage

### Commands

| Command | Keybinding | Description |
|---------|-----------|-------------|
| `jadx-open` | — | Open an APK file and show the class tree |
| `jadx-quit` | — | Close all jadx buffers and stop the server |
| `jadx-goto-definition` | M-. | Jump to the definition of the symbol at point |
| `jadx-rename-at-point` | n | Rename the symbol at point (WIP) |
| `jadx-refresh-buffer` | g | Refresh the decompiled source (WIP) |

### Navigation

In the class tree buffer:
- **RET**: open a class in jadx-mode
- **q**: bury the buffer

In jadx-mode (decompiled source):
- **M-.**: goto-definition on symbol at point
- **n**: rename symbol at point (WIP)
- **g**: refresh the buffer
- **q**: bury the buffer

## Configuration

Customize via `M-x customize-group RET jadx`:

- `jadx-server-jar-path`: Path to `jadx-server-all.jar` (default: relative to package)
- `jadx-server-jvm-args`: JVM arguments passed to the server (default: `("-Xmx4g")`)

## Implementation Status

### Milestone 1: Load & List ✓ (Skeleton)
- Gradle project with jadx-core dependencies
- RPC dispatcher and process management
- OpenHandler and ClassListHandler

### Milestone 2: Decompile & Display (In Progress)
- DecompileHandler (partial)
- jadx-mode and jadx-nav UI integration
- Go-to-definition (WIP)

### Milestone 3: Rename (Planned)
- RenameHandler and EnigmaMapper implementation
- Symbol rename in jadx-mode

### Milestone 4: Status & Polish (Planned)
- Progress notifications from server
- Status buffer (skeleton exists)
- Error handling and process management

## Architecture Notes

See `ARCHITECTURE.md` for detailed design decisions, RPC protocol specification, and caching strategy.

## License

This project is provided as-is for educational and development purposes.

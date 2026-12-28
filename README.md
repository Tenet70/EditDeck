# YamlDeck — In-Game GUI Config Editor

A lightweight, zero-dependency **Paper / Spigot 1.21+** plugin (Java 21) for browsing, editing, and reloading plugin `config.yml` files directly in-game — with optional **Discord** & **HTTP Webhook** integration.

## Features

- **Plugin Selector GUI (54-slot Chest):** Lists all loaded plugins with a `config.yml`, showing version, file size, and pagination.
- **YAML Key Browser & Editor:**
  - **ConfigurationSection (Chest):** Drill into nested sections.
  - **Boolean (Lime / Red Dye):** Click to toggle `true` / `false`.
  - **Integer / Double (Repeater):** Left-click `+1`, Right-click `-1`, Shift-click for exact chat input.
  - **String (Name Tag):** Click to edit via chat (`cancel` aborts).
  - **String List (Book):** Sub-GUI to view, remove, or add entries via chat.
- **Navigation & Safety Bar:**
  - **Back** (`Arrow`) to go up a section or return to the Plugin Selector.
  - **Save & Reload** (`Emerald`) creates a `config.yml.bak` backup (once per session), writes `config.yml`, and calls `reloadConfig()`.
  - **Reload from Disk** (`Clock`) discards unsaved GUI edits, reloads `config.yml` from disk, and calls `reloadConfig()`.
- **Security:** Strictly locks all file access (including symlink checks) to `Bukkit.getPluginsFolder()` and cancels all inventory click/drag events.
- **Discord & HTTP Webhooks (Built-in, Zero Dependencies):**
  - Outbound Discord channel embed notifications on saves/reloads.
  - Optional embedded HTTP server (`POST /webhook/edit`, `GET /webhook/get`, `POST /webhook/reload`) with Bearer token auth.
  - Native Discord Interactions endpoint (`POST /discord`) with Java 21 `Ed25519` signature verification for `/config <get|set|reload>`.

## Commands & Permissions

| Command | Aliases | Permission | Description |
| :--- | :--- | :--- | :--- |
| `/yamldeck` | `/yd`, `/cfgedit`, `/cgui` | `yamldeck.admin` (op) | Open the in-game GUI editor |
| `/yamldeck reload` | — | `yamldeck.admin` (op) | Reload YamlDeck's `config.yml` and webhook server |
| `/yamldeck reload <plugin>` | — | `yamldeck.admin` (op) | Reload a target plugin's `config.yml` and refresh open GUIs |

## Building

```bash
./gradlew clean build
```

Output JAR: `build/libs/YamlDeck-1.0.0.jar` (~52 KB, zero shaded libraries).

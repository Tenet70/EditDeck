# EditDeck — All-in-One WorldEdit & FAWE GUI Companion

A lightweight, production-ready **Paper / Spigot / Folia 1.21+** plugin (Java 21) providing an all-in-one in-game GUI companion for **WorldEdit** and **FastAsyncWorldEdit (FAWE)**, with optional **Vault** and **YamlDeck** integration.

Website: [https://www.kmbk.ca](https://www.kmbk.ca)

![EditDeck Hub & Live Ghost Preview](docs/editdeck-tree-preview.gif)

## Modules

1. **Pattern & Palette Builder (`/ed palette`)** — Drop blocks from your inventory into a 27-slot grid, adjust weights (`+5%` / `-5%`), save/load per-player palettes (`palettes.yml`), and apply `//set` or `//replace` with WorldEdit undo support.
2. **Schematic Browser & Preview (`/ed schem`)** — Asynchronously scans `schematics/` (including subfolders), caches dimensions & volume, loads into your clipboard (left-click), or toggles a particle bounding-box preview (right-click).
3. **Edit History / Undo Inspector (`/ed history`)** — Tracks recent `EditSession` operations per player with **Step Undo / Redo** and **Teleport to Edit**.
4. **Selection Block Counter & Cost Estimator (`/ed count`)** — Counts blocks asynchronously via thread-safe `ChunkSnapshot`s, showing stacks, shulkers, optional **Vault** cost, and **Export to Chat**.
5. **Selection Viewer (`/ed viewer`)** — Highlights your active WorldEdit selection bounds with particles (auto-enabled on join by default).
6. **Brush & Tool Designer (`/ed brush`)** — Configure Sphere, Hollow Sphere, Cylinder, Smooth, and Gravity brushes with radius, mask, and palette patterns, bound to your held item.
7. **Clipboard & Transform Controls (`/ed clip`)** — Copy, cut, rotate (`90°/180°/270°`), flip (`X/Y/Z`), paste (`//paste`, `//paste -a`), and live clipboard particle preview.
8. **Biome Painter & Inspector (`/ed biome`)** — Paginated biome browser with chat search and `//setbiome` application.
9. **Selection Controls & Saved Regions (`/ed sel`, `/ed regions`)** — `//expand vert`, expand/contract/shift, mode switching (`cuboid`, `sphere`, `cyl`, `poly`), and per-player region bookmarks (`regions.yml`).
10. **Quick Generators (`/ed gen`)** — Parametric Sphere, Cylinder, Pyramid, Walls, and Faces generators using your active Palette Builder mix.
11. **YamlDeck Bridge** — Detects **YamlDeck** if installed and adds a quick **Edit Config (YamlDeck)** button in the Hub GUI.

## Commands & Permissions

| Command | Aliases | Permission | Description |
| :--- | :--- | :--- | :--- |
| `/editdeck` | `/ed`, `/wegui` | `editdeck.use` | Open the EditDeck Hub GUI |
| `/ed <module>` | — | `editdeck.<module>` | Open `palette`, `schem`, `history`, `count`, `viewer`, `brush`, `clip`, `biome`, `sel`, `regions`, `gen` |
| `/ed reload` | — | `editdeck.admin` | Reload config, palettes, regions, and schematic cache |

## Proxy bridges

The built JAR also contains companion plugins for **BungeeCord** and **Velocity**. Install the same JAR on the proxy and on each backend server. On the proxy, use `/edproxy status`, `/edproxy ping`, or `/edproxy reload`; these commands require `editdeck.proxy.admin`. Ping and reload are sent to backend servers with connected players.

## Building

```bash
./gradlew clean build
```

Output JAR: `build/libs/EditDeck-1.0.0.jar` (~171 KB, `compileOnly` dependencies).

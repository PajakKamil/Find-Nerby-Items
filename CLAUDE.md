# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

This is a **Minecraft Forge 1.12.2** mod development environment using ForgeGradle 3. The project implements the "Find Nearby Items" mod that scans nearby containers and displays their contents in a GUI.

**Package**: `com.findnearbyitems`
**Mod ID**: `findnearbyitems`
**Version**: 1.1.0
**Forge Version**: 1.12.2-14.23.5.2860

## Build System

This project uses **Gradle** with ForgeGradle 3 plugin for building and running Minecraft mods.

### Essential Gradle Commands

**Initial Setup**:
- Eclipse: `gradlew genEclipseRuns` (or `gradlew eclipse` for project generation)
- IntelliJ IDEA: `gradlew genIntellijRuns` (run after importing build.gradle)

**Development**:
- `gradlew build` - Compile and build the mod JAR
- `gradlew runClient` - Launch Minecraft client with the mod loaded
- `gradlew runServer` - Launch Minecraft dedicated server with the mod loaded
- `gradlew clean` - Clean build artifacts (does not affect source code)
- `gradlew --refresh-dependencies` - Refresh Gradle dependency cache

**Platform-specific**: On Mac/Linux, use `./gradlew` instead of `gradlew`

### Gradle Configuration

- **Java Version**: 1.8 (required)
- **MCP Mappings**: snapshot 20171003-1.12
- **Memory**: Gradle JVM configured with 3GB heap (-Xmx3G) for Minecraft decompilation
- **Gradle Daemon**: Disabled by default

## Project Structure

```
src/main/
├── java/com/findnearbyitems/
│   ├── FindNearbyItems.java              - Main mod class (@Mod annotation)
│   ├── proxy/
│   │   ├── CommonProxy.java              - Common (server) proxy
│   │   └── ClientProxy.java              - Client-specific proxy
│   ├── network/
│   │   ├── PacketHandler.java            - Network packet registry
│   │   ├── PacketRequestScan.java        - Client→Server: Request container scan
│   │   ├── PacketScanResult.java         - Server→Client: Return scan results
│   │   ├── PacketHighlightContainer.java - Client→Server: Highlight request
│   │   ├── ItemStackWrapper.java         - Serialization helper
│   │   └── ItemLocationData.java         - Container location data
│   ├── client/
│   │   ├── KeyBindings.java              - Keybinding handler (H key)
│   │   ├── gui/
│   │   │   ├── GuiContainerFinder.java   - Main GUI showing items
│   │   │   ├── TooltipRenderer.java      - Tooltip rendering utility (uses GuiUtils)
│   │   │   ├── GuiFactory.java           - Config GUI factory
│   │   │   └── ModConfigGui.java         - Config screen
│   │   └── render/
│   │       └── ContainerHighlighter.java - Renders highlighted containers
│   ├── config/
│   │   └── ModConfig.java                - Configuration handler
│   └── util/
│       ├── ContainerScanner.java         - Scans nearby containers
│       └── PositionUtils.java            - Position normalization & comparison utilities
└── resources/
    ├── assets/findnearbyitems/lang/
    │   ├── en_us.lang                    - English localization
    │   ├── ru_ru.lang                    - Russian localization
    │   ├── zh_cn.lang                    - Chinese (Simplified) localization
    │   ├── pt_br.lang                    - Portuguese (Brazilian) localization
    │   ├── pl_pl.lang                    - Polish localization
    │   └── de_de.lang                    - German localization
    ├── mcmod.info                        - Mod metadata
    └── pack.mcmeta                       - Resource pack metadata
```

## Architecture

### Client-Server Communication

This mod uses Forge's **SimpleNetworkWrapper** for client-server communication:

1. **PacketHandler**: Registers all network packets during PreInit
   - `PacketRequestScan`: Client requests server to scan containers
   - `PacketScanResult`: Server sends container inventory data back to client
   - `PacketHighlightContainer`: Client requests server to trigger container highlight

2. **Network Flow**:
   - Client presses H key → Opens GUI
   - Client sends `PacketRequestScan` to server
   - Server scans world using `ContainerScanner`
   - Server sends `PacketScanResult` back to client
   - Client displays items in GUI
   - Client clicks item → sends `PacketHighlightContainer` to server
   - Server triggers highlight effect visible to all players

### Container Scanner Implementation

**Key architectural detail**: In singleplayer, `ContainerScanner` detects the integrated server and switches from client world to server world for accurate inventory data (ContainerScanner.java:42-66). This is necessary because client-side inventory data may be incomplete or out of sync.

**Scanning process**:
1. Gets player position and configured search range
2. In singleplayer: accesses integrated server's world for authoritative data
3. Iterates through all blocks in a cube (range × range × range)
4. Checks each TileEntity to see if it implements `IInventory`
5. Groups items by type (same item/metadata/NBT) with location tracking
6. Returns map of ItemStack → List<ItemLocation>

### Proxy Pattern

- **CommonProxy**: Server-side initialization (empty in this mod)
- **ClientProxy**: Client-only initialization (registers keybindings in Init phase)
- Specified via `@SidedProxy` annotation in main mod class

### Forge Mod Lifecycle

1. **PreInit** (FMLPreInitializationEvent):
   - Load configuration file
   - Register network packets
   - Call proxy preInit

2. **Init** (FMLInitializationEvent):
   - Call proxy init
   - Client: Register keybindings (ClientProxy)

3. **PostInit**: Available but unused in this mod

### MCP Mappings

The project uses "srg names" internally - deobfuscated Minecraft code using snapshot mappings. This allows reading and referencing Minecraft's internal classes and methods.

## Localization

The mod is fully localized and supports multiple languages. All user-facing text uses Minecraft's I18n localization system.

### Supported Languages

- **English (en_us.lang)**: Default language
- **Russian (ru_ru.lang)**: Full Russian translation
- **Chinese Simplified (zh_cn.lang)**: Full Chinese translation
- **Portuguese Brazilian (pt_br.lang)**: Full Portuguese (Brazilian) translation
- **Polish (pl_pl.lang)**: Full Polish translation
- **German (de_de.lang)**: Full German translation

### Localization Coverage

All visible text is localized, including:
- **Key Bindings**: Keybinding names and categories
- **GUI Text**: Window titles, button labels, search hints
- **Messages**: Empty state messages, no-items-found text
- **Tooltips**: Item tooltips showing locations and counts
- **Chat Messages**: Click feedback messages with item locations
- **Configuration**: All config option names and descriptions

### Localization Keys Structure

```
key.findnearbyitems.*                 - Keybinding definitions
key.categories.findnearbyitems        - Keybinding category
gui.findnearbyitems.*                 - GUI text and messages
gui.findnearbyitems.search.*          - Search-related text
gui.findnearbyitems.tooltip.*         - Tooltip text
gui.findnearbyitems.chat.*            - Chat message text
config.findnearbyitems.*              - Configuration GUI text
```

### Adding New Languages

To add a new language:

1. Create a new file: `src/main/resources/assets/findnearbyitems/lang/[locale].lang`
   - Use Minecraft locale codes (e.g., `de_de.lang` for German, `fr_fr.lang` for French)

2. Copy all keys from `en_us.lang` and translate the values (right side of `=`)

3. Preserve formatting placeholders:
   - `%d` - Integer values (e.g., counts, ranges)
   - `%s` - String values (e.g., item names)
   - Example: `gui.findnearbyitems.title=Nearby Items (Range: %d blocks)`

4. No code changes required - Minecraft automatically loads language files based on player settings

### Implementation Details

- Java code uses `I18n.format(key, args...)` for all user-facing strings
- Configuration system uses localization keys for config GUI labels and tooltips
- Formatting is preserved during translation (color codes, item rarity colors in tooltips)
- Search prefixes (@mod, &id, $ore, #tooltip) are documented but not localized for consistency

## Mod Features

1. **Container Scanning**: Scans all IInventory tile entities within configurable range
2. **GUI Display**: Shows all unique items found with total counts
3. **Item Search**: Filter items by name with JEI-style prefixes (@mod, &id, $ore, #tooltip)
4. **Container Highlighting**: Click items to highlight their containers in-world (customizable color)
5. **Configurable Range**: Adjust search range via in-game config GUI or config file
6. **Keybinding**: Press H to open the GUI (configurable in Controls)
7. **Multilingual Support**: Fully localized in 6 languages (English, Russian, Chinese, Portuguese, Polish, German)

## Configuration

**Config File**: `run/config/findnearbyitems.cfg`

Settings:
- `searchRange` (1-64, default: 8) - Cube radius to scan for containers
- `highlightDuration` (1-300, default: 10) - Seconds containers stay highlighted
- `debugMode` (boolean, default: false) - Enable verbose debug logging

**Access via GUI**: Mods menu → Find Nearby Items → Config button

Note: Debug mode enables extensive logging in ContainerScanner showing every block scanned, container found, and item discovered. Useful for troubleshooting but generates significant console output.

## Build Output

- **JAR Location**: `build/libs/`
- **Reobfuscation**: Automatically applied via `jar.finalizedBy('reobfJar')` - produces obfuscated JAR for distribution
- **Working Directory**: Client runs in `run/` directory (preserved between runs)

## Debugging

The mod includes extensive logging for debugging:
- Container scan operations (blocks scanned, containers found, items discovered)
- GUI state (player/world validation, item counts)
- Keybinding events
- Configuration loading
- Network packet transmission (when debug mode enabled)

See `DEBUGGING.md` for detailed debugging guide and common issues.

**Important Note on Architecture**: While the GUI is client-side only, the actual container scanning can happen on either side depending on the network architecture. In singleplayer, scanning intelligently switches to the integrated server world for authoritative data.

## Troubleshooting

- **Missing libraries in IDE**: Run `gradlew --refresh-dependencies`
- **IDE not recognizing Minecraft classes**: Regenerate run configurations with `gradlew genEclipseRuns` or `gradlew genIntellijRuns`
- **Build failures**: Try `gradlew clean` followed by `gradlew build`

## Resources

- Forge Documentation: http://mcforge.readthedocs.io/en/latest/gettingstarted/
- Forge Forums: http://www.minecraftforge.net/forum/
- Forge Discord: discord.gg/UvedJ9m
- ForgeGradle Help: #ForgeGradle on EsperNet IRC
- memorize
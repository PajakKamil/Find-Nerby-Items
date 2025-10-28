# Debugging Guide for Find Nearby Items Mod

## Changes Made

### 1. Added Extensive Debug Logging
All major components now have detailed logging to help identify issues:

- **ContainerScanner**: Logs every scan operation, including:
  - Player position and search range
  - Number of blocks scanned
  - Number of containers found
  - Details of each container (type, position, slot count)
  - Items found in each slot
  - Total unique item types and quantities

- **GUI (GuiContainerFinder)**: Logs:
  - When GUI is refreshed
  - Player and world validation
  - Number of items found before/after filtering

- **KeyBindings**: Logs:
  - When keybinding is registered (on mod init)
  - When H key is pressed
  - Player/world validation status

- **Main Mod Class**: Logs:
  - Mod initialization steps
  - Config values loaded

### 2. Added Mod Options Configuration
You can now configure the mod through the Minecraft Mods menu:

1. Click "Mods" button in main menu or pause menu
2. Find "Find Nearby Items" in the list
3. Click "Config" button
4. Adjust settings:
   - **searchRange**: How many blocks to scan (1-64, default: 8)
   - **highlightDuration**: How long containers glow (1-300 seconds, default: 10)

Config file location: `run/config/findnearbyitems.cfg`

## How to Debug

### Step 1: Check the Logs

When you run the game with `gradlew runClient`, watch the console output for these key messages:

**On Mod Load:**
```
[FindNearbyItems]: Find Nearby Items mod initializing...
[FindNearbyItems]: Config loaded: searchRange=8, highlightDuration=10
[FindNearbyItems]: Registering key bindings...
[FindNearbyItems]: Registered keybinding: H key for opening container finder GUI
[FindNearbyItems]: Find Nearby Items mod initialization complete!
```

**When You Press H:**
```
[FindNearbyItems]: Key pressed! Opening container finder GUI...
[FindNearbyItems]: Player and world are valid, opening GUI
[FindNearbyItems]: GUI: Refreshing items...
[FindNearbyItems]: GUI: mc.player = EntityPlayerSP[...]
[FindNearbyItems]: GUI: mc.world = WorldClient[...]
[FindNearbyItems]: === Starting container scan ===
[FindNearbyItems]: Player position: BlockPos{x=..., y=..., z=...}
[FindNearbyItems]: Search range: 8
[FindNearbyItems]: World side: CLIENT
```

**If Containers Are Found:**
```
[FindNearbyItems]: Found container at BlockPos{...}: TileEntityChest with 27 slots
[FindNearbyItems]:   Slot 0: Oak Wood Planks x64
[FindNearbyItems]:   Created new item type: Oak Wood Planks
[FindNearbyItems]:   Found 5 items in this container
[FindNearbyItems]: Scanned 4913 blocks, found 3 containers
[FindNearbyItems]: Found 12 unique item types
[FindNearbyItems]: Total items: 234
```

### Step 2: Common Issues and Solutions

#### Issue: GUI opens but shows no items

**Check the logs for:**
1. **"Scanned X blocks, found 0 containers"**
   - No containers are in range
   - Try standing closer to chests
   - Increase search range in config

2. **"Found X containers" but "Found 0 unique item types"**
   - Containers are empty
   - Put some items in nearby chests

3. **"World side: SERVER"** instead of CLIENT
   - This shouldn't happen with clientSideOnly=true
   - Check if the mod is properly client-side only

#### Issue: GUI doesn't open when pressing H

**Check the logs for:**
1. No "Key pressed!" message
   - Keybinding might conflict with another mod
   - Check Controls settings in Minecraft
   - Try rebinding to a different key

2. "Cannot open GUI: player=null" or "world=null"
   - You're not in a world yet
   - Join/create a world first

#### Issue: Containers not highlighting when clicked

**This is working correctly if:**
- You see chat message: "Highlighting X container(s) with [Item Name]"
- Check that you're looking at the right location
- Highlight lasts 10 seconds by default (configurable)
- Highlight is cyan/turquoise colored

### Step 3: Testing Checklist

1. **Start the game**: `gradlew runClient`
2. **Check startup logs** for successful initialization
3. **Create/join a world**
4. **Place some chests** nearby (within 8 blocks)
5. **Put items in the chests**
6. **Press H key**
7. **Check console** for scan results
8. **Verify GUI** shows the items
9. **Click an item** to highlight its container
10. **Check config GUI** via Mods menu

### Step 4: Log Levels

The mod uses different log levels:
- **INFO**: Normal operation events
- **DEBUG**: Detailed scan information (may need to enable debug logging)
- **WARN**: Potential issues
- **ERROR**: Critical problems

To enable DEBUG logs, check your `run/config/forge.cfg` or launch arguments.

## What to Report

If the mod still doesn't work after following these steps, please provide:

1. Full console log from startup to when you try to use the mod
2. Your config file contents (`run/config/findnearbyitems.cfg`)
3. Minecraft version and Forge version
4. List of other mods installed
5. Exact steps to reproduce the issue
6. Screenshots of the GUI and surrounding area

## Quick Test

To quickly verify the mod works:

1. Start game: `gradlew runClient`
2. Create new world (Creative mode recommended)
3. Place a chest at your feet
4. Put any item in the chest (e.g., dirt)
5. Press H
6. You should see the item in the GUI
7. Click the item
8. The chest should highlight in cyan
9. Check console logs for "Found 1 containers" message

If this works, the mod is functioning correctly!
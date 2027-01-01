<div align="center">

<img src="docs/logo.webp" width="150" alt="AlphaLemuroid Logo" />

# AlphaLemuroid

[![Release](https://img.shields.io/github/v/release/BetterCallShiv/AlphaLemuroid?style=flat-square&logo=github&logoColor=00C64E&label=Release&labelColor=000000&color=008F39)](https://github.com/BetterCallShiv/AlphaLemuroid/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/BetterCallShiv/AlphaLemuroid/total?style=flat-square&label=Downloads&labelColor=000000&color=111827)](https://github.com/BetterCallShiv/AlphaLemuroid/releases)
[![Last Commit](https://img.shields.io/github/last-commit/BetterCallShiv/AlphaLemuroid?style=flat-square&label=Updated&labelColor=000000&color=1F2937)](https://github.com/BetterCallShiv/AlphaLemuroid/commits)
[![Stars](https://img.shields.io/github/stars/BetterCallShiv/AlphaLemuroid?style=flat-square&logo=github&label=Stars&labelColor=000000&color=18181B)](https://github.com/BetterCallShiv/AlphaLemuroid/stargazers)

[![Open Issues](https://img.shields.io/github/issues/BetterCallShiv/AlphaLemuroid?style=flat-square&logo=github&label=Open%20Issues&labelColor=000000&color=D97706)](https://github.com/BetterCallShiv/AlphaLemuroid/issues?q=is%3Aissue+is%3Aopen)
[![Closed Issues](https://img.shields.io/github/issues-closed/BetterCallShiv/AlphaLemuroid?style=flat-square&logo=github&label=Closed%20Issues&labelColor=000000&color=008F39)](https://github.com/BetterCallShiv/AlphaLemuroid/issues?q=is%3Aissue+is%3Aclosed)

<a href="https://github.com/BetterCallShiv/AlphaLemuroid/releases/latest">
  <img src="https://img.shields.io/badge/Download_APK-00A843?style=for-the-badge&logo=android&logoColor=white" width="220">
</a>

**AlphaLemuroid** is an enhanced feature-rich fork of [Lemuroid](https://github.com/Swordfish90/Lemuroid) adding extra features like Vulkan Renderer, Custom GPU Drivers (AdrenoTools), RetroAchievements Tracking, Play Activity, Live Gameplay Rewind, 20+ Retro Display Shaders, RetroArch Overlays & Bezels, 5-Step HD Upscaling, Advanced HUD Editor, Custom Combo & Turbo Buttons, Custom Data Folder, Game Media scraping, Multi-Platform Cheats & 60 FPS Patches, 3DS Mods, IPS Patching, Full App Backup & Restore, Unlimited Save States, Interactive UI and much more.


</div>

---

## 📸 Screenshots

| <img src="docs/screenshots/home.jpg" width="270" alt="Home Screen"/> | <img src="docs/screenshots/discover.jpg" width="270" alt="Discover & Collections"/> | <img src="docs/screenshots/systems.jpg" width="270" alt="System Grid View"/> |
|:---:|:---:|:---:|
| **Continue Playing** | **Collections** | **Genre Filters** |

| <img src="docs/screenshots/favorites.jpg" width="270" alt="Favorites Screen"/> | <img src="docs/screenshots/stats.jpg" width="270" alt="Library Stats"/> | <img src="docs/screenshots/details.jpg" width="270" alt="Game Details"/> |
|:---:|:---:|:---:|
| **Favorites** | **Library Statistics** | **Game Details & Media** |

| <img src="docs/screenshots/details_ra.jpg" width="270" alt="Game Details RA"/> | <img src="docs/screenshots/ra_sheet.jpg" width="270" alt="RetroAchievements Sheet"/> | <img src="docs/screenshots/ra_modal.jpg" width="270" alt="Achievement Details Modal"/> |
|:---:|:---:|:---:|
| **RA Progress & File Info** | **Achievements Sheet** | **Achievement Details** |

| <img src="docs/screenshots/ra_banner.jpg" width="270" alt="In-Game Unlock Banner"/> | <img src="docs/screenshots/cheats.jpg" width="270" alt="In-Game Cheat Manager"/> | <img src="docs/screenshots/patches.jpg" width="270" alt="In-Game ROM Patch Manager"/> |
|:---:|:---:|:---:|
| **Achievement Banner** | **Cheat Manager** | **ROM Patches** |

| <img src="docs/screenshots/backup_create.jpg" width="270" alt="Create Backup Dialog"/> | <img src="docs/screenshots/backup_progress.jpg" width="270" alt="Backup Progress"/> | <img src="docs/screenshots/restore_success.jpg" width="270" alt="Restore Summary"/> |
|:---:|:---:|:---:|
| **Selective Backup** | **Live Backup Progress** | **Restore Summary** |

| <img src="docs/screenshots/hud_editor_lynx.jpg" width="270" alt="Advanced HUD Editor Controls"/> | <img src="docs/screenshots/hud_editor_grid.jpg" width="270" alt="HUD Editor Symmetry Grid"/> | <img src="docs/screenshots/hud_custom_n64.jpg" width="270" alt="Custom N64 HUD Layout"/> |
|:---:|:---:|:---:|
| **Advanced HUD Editor** | **Grid & Snap Mode** | **Custom HUD Testing** |

| <img src="docs/screenshots/landscape_main.jpg" width="870" alt="Landscape Mode"/>
|:---:|
| **Landscape Mode UI** |

| <img src="docs/screenshots/landscape_gameinfo.jpg" width="870" alt="Landscape Game Info"/>
|:---:|
| **Landscape Game Info** |

---

## 🌟 Key Features & Changelog

### 1. RetroAchievements Tracking Support

* **Native C++ Engine:** Integrated the official `rcheevos` C library directly into our native LibretroDroid core

* **Strict Hardcore Mode Enforcement:**
  * **Save States & Load States:** Fully disabled in the pause menu and hotkeys.
  * **Auto-Save Bypassed:** Auto-save serialization and boot-time state restores are disabled.
  * **Slot Saves Blocked:** Manual slot operations are denied with an on-screen warning toast.
  * **Cheats & Rewind Disabled:** Native cheat injection and rewind buffers are strictly locked out during Hardcore gameplay.
  * **Casual Fallback:** RetroAchievements doesn't count Hardcore unlocks for this app so games continue in Casual mode and achievements are earned there.

* **Offline Achievements:** Games you opened or played online before keep their achievements without internet. Unlocks are saved on the device and sent to RetroAchievements as Casual unlocks when you're back online.

* **Spectator Mode:** Optional switch that shows achievements but sends nothing to RetroAchievements. Unlocks stay on the device. An account is still needed to load the achievement list.

* **Rich UI & Progression:**
  * **Game Details Badge Row:** Horizontal scrolling shelf displaying high-res unlocked and locked badge icons directly from RetroAchievements.
  * **Expandable Bottom Sheet:** Draggable bottom sheet with unlock timestamps, progress indicators and point counters.
  * **Animated In-Game Notification Banner:** Banner displaying badge, achievement title, points and trophy icon upon unlocking an achievement.

* **GameCube & Wii:** Achievements work with `.iso`, `.gcm`, `.rvz`, `.gcz`, `.ciso`, `.wbfs` and `.m3u` files, also inside `.zip` or `.7z`. Wii games need a full disc image: trimmed copies (most `.wbfs` files) usually aren't recognized. `.wia`, `.tgc`, `.dol` and `.elf` can't be identified.

* **PlayStation 2:** Achievements work with `.iso`, `.chd`, `.cue`/`.bin`, `.img` and `.m3u` files, also inside `.zip` or `.7z`. `.cso`, `.zso` and `.elf` can't be identified. In Hardcore Mode the CPU clock can't go below 100% and CPU cycle skip stays off.

* **PSP:** Achievements work with `.iso`, `.pbp` and `.chd` files (made as CD or DVD). `.cso` can't be identified.

---

### 🎨 2. Modern UI Revamp & Home Screen

* **Continue Playing Hero Card:**
  * Large spotlight card on the Home screen for the game you're currently playing.
  * Displays the game cover, system tag, rating, when you last played and total playtime.
  * One-tap Resume to jump straight back into the game or Details to open its info page.

* **Rich Game Info Page:**
  * Dedicated game detail screen with banners, logo wheels, release year, developer/publisher, user ratings and full synopsis.
  * Media gallery to browse screenshots, title screens and watch gameplay videos.
  * File info card displaying disk path, file size, ROM CRC32 checksum, metadata source and total playtime.

* **Custom Collections & Dynamic Shelves:**
  * Create, rename and manage custom collections directly from the Home screen.
  * Top rated shelf featuring a Shuffle button to rotate through your highest-rated titles.
  * Discover shelf to highlight unplayed gems from your library.

* **Play Activity & Insights:**
  * Collapsible **Play Activity** card on Home showing **Today** (or active range), **Avg session**, **Total time** and recent sessions with quick range switching (**Today**, **7 days**, **This month**, **This year**, **All time**).
  * Dedicated **Play Activity** screen with interactive bar charts (4-hour, daily, monthly and yearly views with period stepping), a color-shaded **Calendar heatmap** to jump to any date, tappable highlight pills (**Current Streak**, **Best Streak**, **Longest Play**, **Top Game**, **Top System**) with rich detail dialogs, multi-platform & search filters, sorting, **Group by game**.
  * Preserves deleted games in history with grayscale cached thumbnails and lets you view or delete per-game sessions by tapping **Playtime** inside **Game Details**.

* **Library Statistics Overview:**
  * Quick-stats pill on Home showing total games, systems, played count and offline media size.
  * Dialog featuring played/scraped progress bars, total playtime and a sorted games-by-system distribution chart.

* **Landscape UI Mode & Screen Rotation:**
  * Adaptive navigation rail and widescreen layouts across Home, Systems, Games, Favorites and Settings for phones and handhelds.
  * Lock screen orientation to **Portrait**, **Landscape** or **Reverse landscape** globally for the app or per game and system in the in-game menu.

* **UI & Launch Animations:**
  * **Launch animation** toggle under **Settings → Appearance** for the cover-zoom game launch transition, holding the zoomed box art seamlessly through game loading.
  * Synced horizontal tab slides, directional Systems ↔ Games transitions and a full-screen sliding **Settings** window.

* **Independent Layouts, Carousels, Game Icons & AMOLED System Tray:**
  * Separate **Platforms** and **Games** layout selectors in **Appearance Settings** and top-bar menus (Grid / Carousel / Vertical Carousel / Original Cover / List).
  * Optional **Vertical Carousel** layout for Platforms and Games with a 2-pane landscape view, plus **Small**, **Medium** or **Large** cover size options for both carousels.
  * Optional **Carousel view** accessible via the 3-dot menu (`⋮`) or **Settings → Appearance** to browse systems and games in a horizontal coverflow layout with game artwork backdrops, release year, user ratings, developer/publisher info and genre tags.
  * Optional **AMOLED system tray** toggle (automatically enabled with **AMOLED Mode**) to remove colored card backgrounds on Systems for a clean AMOLED look.
  * **Systems Refresh & Scrape:** The `↻` button on Systems offers **Rescan** and **Scrape** actions with a dedicated per-system scrape icon.
  * **Game Icons:** New **Game icons** option in **Appearance Settings** shows a game's own icon instead of its cover for **DS**, **3DS**, **Java**, **PSP**, **PS1** (EBOOT), **PS Vita**, **Dreamcast**, **GameCube** and **Wii** (after the game has saved once) and automatically uses the icon when no cover is available.

* **Home Screen Toggles & Play History Cleanup:**
  * Independently show or hide **Top rated**, **Collections**, **Discover**, **Play Activity** and **Library Stats** sections under **Settings → Appearance → Home Screen**.
  * Toggle **Record play activity**, reset total accumulated playtime (including play activity history) or clear recent play history (**Continue playing**, **Recent** and Played count) under **Settings → Library & Storage → Play History & Stats** without affecting saves or favorites.

---

### 🌐 3. High-Performance Metadata & Offline Media Scraper

* **3 Scraping Modes:**
  * **Mixed (Default):** Queries ScreenScraper and IGDB in parallel, scores synopses by quality to skip store blurbs and links and merges missing descriptions, genres, ratings and artwork.
  * **ScreenScraper:** Exclusively uses ScreenScraper metadata and media.
  * **IGDB:** Exclusively uses IGDB metadata and media.

* **Customizable Media Types:**
  * Choose box art style (2D, 3D).
  * Selectively download: Box Art, Hero Banners, Fanarts, Logo Wheels, Gameplay Screenshots, Title Screens and Gameplay Videos.

* **Advanced Media Quality:**
  * Choose per-media image quality (`5%–100%`) and native-resolution downloads under **Settings → Scraper → Media Quality → Advanced**.

* **Background Batch Scraping & Dual Notifications:**
  * Scrape individual systems or entire libraries in the background via WorkManager.

* **Offline Media Storage Manager:**
  * Local Recalbox-style directory structure (`media/<system>/<type>/` inside your active Data Folder).
  * Interactive Media storage settings screen with collapsible per-system dropdowns to view and delete specific media categories individually.

* **Custom Details & Artwork Editor:**
  * Manually edit game titles, developer/publisher, release date, ratings, genres, franchise tags and synopsis directly from Game Details (great for homebrew ROMs, ROM hacks or when auto-scraping is disabled).
  * Pick custom Front & Back Box Art, Hero Banners, Logos and up to 12 Screenshots stored locally inside custom-covers/ kept separate from scraper cache cleanup with full reset support.

---

### 🎮 4. System Games, Favorites & Search

* **Grid, Carousel, Vertical Carousel, Original Cover & List Views:**
  * Switch between Fixed Grid, Carousel, Vertical Carousel, Original Cover (full uncropped box art at its natural aspect ratio) and classic List view via the 3-dot menu (`⋮`) or Settings, independently for Platforms and Games.
  * Choose custom Grid Columns independently for Portrait and Landscape modes.

* **Multi-Select Genre Filtering:**
  * Multi-select genre tags in Games and Favorites to easily filter your library.

* **Deep Metadata Search:**
  * Search your library by game titles, filenames, developer name, publisher, genres, release year, synopsis and ROM CRC32 hash.
  * Auto-opens the keyboard on touch tap while staying closed on `L1`/`R1` gamepad switching.

* **Sort Options:**
  * Sort by Name (A–Z / Z–A), Recently Played, Most Played, Highest Rated, Most Rated (highest user rating count) or Release Date.

* **Controller UI Navigation:**
  * Navigate the entire interface with a physical controller using customizable **UI Navigation Shortcuts** (defaulting to **L1 / R1** tab switching, **L2 / R2** alphabetical quick-jump, **X** for Game Details, **Start** for Search and **Select** for Home), right-stick scrolling and clear focus pop-out highlights across Home, Grids, Carousels, Search, Game Details and Settings.
  * Optional **Swap A and B in menus** toggle under **External devices** (**B** confirms and **A** goes back without affecting in-game controls).

---

### 📁 5. Multi-Folder & Compressed ROM Support

* **Multiple Storage Directories:**
  * Add multiple independent ROM directories across internal storage and external SD cards.

* **Native .7z & .zip Archive Support:**
  * Built-in native C++ extraction via LibretroDroid for fast and low-memory .zip/.7z playback from any storage folder.
  * Works with cartridge ROMs and multi-track / compressed disc archives. (.gdi, .cue + .bin, .chd, .cdi, .iso, .pbp, .rvz, .wbfs, .gcz)
  * Note: Arcade romsets (**MAME 2003-Plus** & **FBNeo**) support `.zip` only and are detected automatically in any folder.

---

### 📦 6. Complete App Backup & Restore

* **One-Click Full & Selective Backup:**
  * Create portable .zip backup archives containing any combination of your data:
    * **Game Saves (`.srm` & System Save Data):** In-game battery/memory card saves plus PSP, PS Vita, 3DS, GameCube, Wii and Java Phones (`saves/nano_j2me/`) system save directories.
    * **PlayStation 2 Memory Cards:** One per game in `<DataFolder>/system/pcsx2/memcards/games` (compressed as `.ps2.gz`), slot 2 (`Mcd002.ps2`) is shared by all games; replaced cards (last 3 times) in `memcards-previous`.
    * **Save States (`.slot*` & metadata):** Full state dumps, custom titles and screenshot preview thumbnails.
    * **Scraped Offline Media:** Box arts, hero banners, fanarts, logo wheels, screenshots, title screens and gameplay videos.
    * **Overlays & Bezels:** Imported RetroArch `.cfg` overlay packs, animated handheld skins and custom bezel images.
    * **Cheats (`.cht`):** Discovered, imported and custom cheat codes.
    * **Custom Collections:** User-created collections and playlist entries.
    * **Play Activity History:** Recorded play sessions and cached session thumbnails with duplicate-safe restore.
    * **Game Database & Metadata:** Cache of scraped titles, genres, ratings, developer info, play statistics, plus custom user-edited details & artwork.
    * **Application Settings:** Core configurations, touch controller and custom HUD layouts and app preferences.

---

### 🎛️ 7. Advanced HUD & Touch Controls Editor

* **HUD Visual Styles (Classic, Outline, Glass & Flat):** Switch between Classic, Outline, Glass and Flat button styles under **Settings → Controls → HUD style** or from the Edit Controls dialog.
* **Bean-Shaped L/R Buttons:** Enable classic curved L / R bean buttons under **Settings → Controls → Bean-shaped L/R buttons**.
* **3DS D-Pad & Joystick Swap:** Swap the on-screen D-pad and joystick positions for Nintendo 3DS under **Settings → Controls** or **Core Settings → Nintendo 3DS**.
* **Quick Save & Quick Load HUD Buttons:** Add optional one-tap **Quick Save** and **Quick Load** buttons directly onto your touch layout from the **Advanced HUD Editor**.
* **Custom Combo & Macro Buttons:** Add up to 8 custom on-screen combo buttons per console in the Advanced HUD Editor binding 2–4 inputs.
* **Turbo (Rapid-Fire) & Trigger Modes:** Configure **Hold** or **Toggle** trigger modes alongside a **Turbo (Rapid-fire)** toggle for any buttons with 5 customizable rapid-fire speeds (`5`, `10`, `15`, `20`, `30 taps/sec`).
* **Button Toggle / Latch & Analog Stick Hold-to-Lock:** Lock any gameplay button, D-Pad / C-Button direction or analog stick direction held down hands-free.
  * **How to use — Standalone buttons (`L`, `R`, `Z`, `ZL`, `ZR`, `Rear Touch`, `Start`, `Select`, `Mic`, `Close Lid`, `Shake`, ungrouped buttons):** Open **Pause Menu → Edit Controls → Advanced HUD Editor**, tap the button, switch **`Hold` → `Toggle`** (shows a **`T`** badge) and tap **Save**. In-game, quick taps still work normally; hold for **1.5 seconds** until the ring fills and vibrates to latch it held down and tap once to release.
  * **How to use — Grouped Face Buttons & D-Pad / C-Buttons:** Tap the Face Button cluster or D-Pad in the **Advanced HUD Editor**, tap the button(s) or direction(s) you want under **`Toggle:`** (e.g., `B` or `Right` — shows **`T·B`** / **`T·→`** / **`T·2`**) and tap **Save**. In-game, hold that button or direction for **1.5 seconds** to latch it and tap it again to release. Your picks sync automatically if you later **Split** or merge the group.
  * **How to use — Analog Stick Hold-to-Lock (1.5s):** Tap **Left Analog** or **Right Analog** in the **Advanced HUD Editor**, enable **`Hold-to-lock (1.5s)`** (shows an **`L·1.5s`** badge) and tap **Save**. In-game, push and hold the stick steadily past center at any angle for **1.5 seconds** until the progress ring fills and vibrates, then lift your thumb — it stays locked at that exact position. Touch the stick again anytime to unlock immediately.
  * **Safety:** Opening the pause menu, rotating the screen, opening the **Advanced HUD Editor**, hiding the control or connecting a physical gamepad automatically releases all latched buttons, directions and sticks.
* **Move, Resize & Hide Buttons:** Drag individual buttons and sticks anywhere on screen, split D-Pad/face button groups, resize controls (`0.5x`–`2.2x`) or hide ones you don't need.
* **Java Phone Touch Layouts:** Choose between **Phone** and **Keypad + Arrows** (number keys on the left, arrows with diagonals and OK on the right) under **Controller 1** in the in-game **Settings** and split the keypad and arrows of both layouts into single buttons.
* **Custom HUD Opacity:** Adjust overall or per-control button transparency (`5%`–`100%`) per console and orientation from the Edit Controls dialog or Advanced HUD Editor.
* **Movable & Resizable Game Screen:** Move the game screen anywhere you want and resize it by dragging the corner or using the Width/Height sliders.
* **Alignment Grid & Snap / Free Move:** Turn on the grid to line controls up evenly across the center line and toggle between Snap and Free move right from the toolbar.
* **Export & Import Layouts (JSON):** Export your full HUD setup (including custom combo and turbo buttons) in one tap to share with friends or import a layout with a live edit preview.
* **Easy Reset & Backups:** Reset a single control or the whole layout anytime with full Backup & Restore support.

---

### ⚡ 8. Cheats, IPS Patching, Rewind, Unlimited Save States & Gameplay Tweaks

* **Live Gameplay Rewind:**
  * Dedicated on-screen HUD Rewind button and gamepad shortcut to reverse gameplay in real time across 35 supported systems.
  * Choose between 1x / 2x / 3x rewind speeds and 32 MB / 64 MB / 128 MB / 256 MB rewind memory limit under **Settings → General**.

* **In-Game HUD Speed Button (Fast-Forward & Slow Motion):**
  * Dedicated on-screen HUD button (`⏩`) to switch the selected game speed ON / OFF.
  * Single Tap: Instantly toggles the selected speed.
  * Long-Press: Opens the game speed dialog (0.25x / 0.50x / 0.75x / 2x / 3x / 4x / 5x / 8x / 10x).
  * Slow motion keeps short button taps, so no press gets lost. It is disabled in RetroAchievements Hardcore Mode.
  * Smooth audio rate tracking during fast-forward prevents pitch wobble and keeps audio playing at higher speeds.
  * Configure default speed globally under **Settings → General → Game speed**.

* **In-Game HUD Screenshot Button:**
  * Dedicated on-screen HUD button built directly into the controls to capture instant screenshots.
  * Saves lossless PNG screenshots directly to your gallery under Pictures/AlphaLemuroid/.

* **Live FPS Counter Overlay:**
  * Toggle the on-screen FPS counter live from **Settings → General** or the in-game pause menu.

* **Unlimited Save States & State Management:**
  * Replaced the fixed 4-slot limitation with support for unlimited dynamic save state slots.
  * Custom state naming: Rename save states with descriptive titles directly from the menu.
  * Delete individual save states and thumbnails with instant list refresh.
  * Clean Material 3 context menu accessible via the 3-dots button (`⋮`) or by long-pressing any state card.

* **Multi-Platform Cheats, 60 FPS Patches, Online Search & Auto Discovery:**
  * Built-in cheat injection for NES, SNES, Game Boy, Game Boy Color, Game Boy Advance, Nintendo 64, Nintendo DS, Sega Genesis / Mega Drive, Sega CD, Sega 32X, Sega Saturn, Sega Master System, Sega SG-1000, Game Gear, PC Engine SuperGrafx, PlayStation and PlayStation Portable.
  * File-backed cheats, **60 FPS** patches and visual/bug-fix patches for **PlayStation 2** (`.pnach`), **GameCube & Wii** (Gecko, Action Replay & `[OnFrame]` `.ini`/`.txt`) and **Nintendo 3DS** (`Azahar`/`Citra` `.txt`), synced automatically before boot (restart required after changes) and disabled in RetroAchievements Hardcore Mode.
  * Supports Game Genie, Pro Action Replay, Action Replay, GameShark, CodeBreaker, CWCheat, PNACH, Gecko, Gateway / AR and Raw codes.
  * Built-in Online Cheat Search powered by [Libretro](https://github.com/libretro/libretro-database), **CWCheat DB+** (PSP), **PCSX2 Patches / PS2 Cheats** (plus bundled PS2 patches), **Dolphin Gecko DB / Official / GeckoArchive** (plus bundled Dolphin patches) and **3DS 60 FPS / Sharkive / CTRPF** repositories.
  * Automatically detects `.cht`, `.pnach`, `.ini` and `.txt` cheat files in your ROM folder as well as inside `.zip` and `.7z` archives.
  * Import and export cheat files with live search, selective checkboxes and Merge / Replace modes before applying.

* **3DS ExeFS / LayeredFS Mod Manager:**
  * Built-in `.ips`, `.bps` and `.zip` mod importer and toggle manager inside the Nintendo 3DS Cheats screen for `<saves>/Azahar/load/mods/<TitleID>/`.

* **In-Game IPS ROM Patching:**
  * Built-in IPS patch engine that applies ROM hacks directly in memory without altering your original ROM file.
  * Automatically detects `.ips` patch files in your ROM folder (e.g. `GameName.ips` for `GameName.zip` or `GameName.7z`) as well as any `.ips` files inside `.zip` and `.7z` archives.
  * Manage active patches via the pause menu with instant reload support.

* **Expanded Keyboard & Controller Shortcuts:**
  * Bind Space, Backspace, Tab, number keys and Shift / Ctrl / Alt on external keyboards.
  * Assign single gamepad buttons or multi-key combos across 10 hotkey actions like Pause Menu, Quick Save, Quick Load, Speed, Rewind, Reset, Capture Screenshot, Mute Audio, Exit to Library and Exit App with extra gamepad key compatibility and duplicate-binding override prompts.
  * Configure whether swipe-back or system Back opens the pause menu under **Settings → Gameplay**.

* **Gamepad Button Combos & Macros:**
  * Bind physical controller buttons to multi-button combos (2–4 inputs) or single-button rapid-fire macros per controller under **Settings → Controls & Overlays → External devices → Button Combos & Macros**.
  * Configure **Hold** or **Toggle** trigger modes, optional **Turbo (Rapid-fire)** speeds (`5`, `10`, `15`, `20`, `30 taps/sec`), custom labels and one-tap **Import from HUD** combo templates.

* **DS & 3DS Dual-Screen Layouts & Stylus Multitouch:**
  * Switch between **Top-Bottom**, **Left-Right / Side-by-Side**, **Hybrid Top**, **Hybrid Bottom**, **Flipped Hybrid** (DS, small screens on the left), **Large/Small** and **Single Screen (Top / Bottom Only)** layouts for Nintendo DS and Nintendo 3DS.
  * True multi-touch stylus support lets you use the touch screen while holding virtual buttons alongside dedicated DS Microphone and Close Screen controls.

* **Playtime Tracking:**
  * Accurately tracks foreground playtime (pausing when switching apps or locking the screen), automatically merges short breaks within 5 minutes on the same day and feeds both per-game totals and **Play Activity** history.

---

### 💾 9. Custom Data Folder

* **User-Selectable Data Folder (`Settings → Data Folder`):**
  * Choose any accessible folder on shared internal storage or an SD card to store emulator data.
  * Makes it easy to load HD/custom texture packs, edit emulator config files, manage BIOS files or install 3DS digital titles/updates/DLC directly via file manager or PC.

* **Safe Automatic Migration:**
  * Verifies destination free space, write access and file sizes via temporary staging before committing database URI updates and cleaning old managed folders.
  * Detects existing files at the destination and prompts to Keep Destination Files or Overwrite with Current Data.

* **Backup/Restore, Reset & Launch Safeguards:**
  * Preserves your custom Data Folder across Factory Reset and cross-device Backup Restores.

---

### ✨ 10. Retro Display Shaders, Sharpening, Aspect Ratio, 5-Step HD Mode & Motion Blur

* **5-Step HD Upscaling:** Expanded HD Mode from 3 steps to 5 steps: Low, Medium, High, Very High and Ultra.

* **19 New Retro Display Filters:**
    * **Classic:** Auto, Sharp, Smooth, CRT, LCD
    * **Interpolation:** AANN, Pixel AA, Smuberstep, Pixellate, Sharp-Bilinear
    * **CRT:** CRT-Geom, Fake-CRT-Geom, ZFastCRT
    * **Handheld:** DOT, LCD-Grid-V2, Retro-V2
    * **Smoothing:** SABR, SuperEagle, xBRZ Freescale, 3xBRZ, ScaleFX, ScaleFX-Hybrid, ScaleFX+rAA
    * **Sharpening:** FidelityFX CAS

* **FidelityFX CAS Sharpening Toggle:** Stack live sharpening on top of any shader right from **Settings → General** or the in-game pause menu.

* **Live In-Game Filter Switching:** Switch **Display filter** directly from in-game pause menu.

* **Aspect Ratio & Full-Screen (Stretch) Mode:** Switch between **Original**, **Full Screen (Stretch)**, **4:3** and **16:9** directly from the in-game pause menu or under **Settings → General**.

* **Motion Blur (Mix-Frames):** Dedicated Mix-Frames toggle under **Settings → General**

---

### 🖼️ 11. RetroArch Overlays, Bezels & Custom Handheld Skins

* **Full RetroArch `.cfg` Support:**
  * Supports both **Bezel / Artwork Overlays** (e.g., The Bezel Project, arcade frames, handheld borders) and **Interactive Touch Gamepad & Animated Handheld Skins** (multi-page `overlay_next` / `next_target`, `rect`/`radial` hitboxes, `dpad_area`, `abxy_area`, `analog_left`/`right`, `range_mod`, `reach_*`, `alpha_mod`, `movable` sticks, compound buttons and emulator hotkeys).

* **Automatic Screen Cutout Fitting:**
  * Automatically detects the transparent screen window on single-image bezels and multi-layer stitched handheld skins, fitting the game viewport cleanly inside the frame across Portrait, Landscape and Android TV.

* **Easy Import & Local Storage:**
  * Import `.zip` overlay packs, standalone `.png`/`.webp` bezel images (auto-wrapped into a ready-to-use `.cfg`), individual `.cfg` files or unzipped overlay folders directly from **Pause Menu → Display → Overlay** or **Settings → General → Overlays & Bezels**.
  * Stored cleanly inside `<DataFolder>/overlays/` with automatic Data Folder migration and Backup & Restore support.

* **Per-Game, Per-System & Global Scoping:**
  * Assign different overlays per game, per system (e.g., all GBA or NES games) or globally, with live **Opacity** (seamless offscreen compositing) and **Scale** sliders, automatic hiding of default touch controls for interactive skins and configurable gamepad visibility behavior.

* **Layered Overlay Stacking:**
  * Stack Touch Pad, Bezel and Scanline / Effect overlays together with separate opacity sliders.

---

### 🎛️ 12. Per-Game & Per-System Settings Profile

* **Per-Game & Per-System Settings:** Set different Display, HD Mode, Game Speed, Rewind and Core Options for each game, per system or globally right from the pause menu.

---

### 🔥 13. Vulkan Renderer

* **Vulkan Graphics Backend:** Switch between OpenGL and Vulkan globally, per system or per game with full support for all shaders, HD Mode, CAS sharpening and automatic OpenGL fallback.
* **Custom GPU Drivers (AdrenoTools):** Import, manage and select custom `.zip` Vulkan GPU drivers (such as Mesa Turnip) globally, per system or per game via **Custom GPU Driver** in **Display Settings**, **Core Settings** and the in-game menu, with isolated `:vkprobe` testing, per-driver crash isolation, automatic Vulkan shader cache clearing on driver switch and a one-tap **Switch back to System Driver** if a driver fails.
* **Supported Vulkan Cores:** PPSSPP, SwanStation, Flycast, Mupen64Plus-Next / ParaLLEl-RDP, Azahar, Dolphin, Vita3K and ARMSX2.
* **Dolphin GameCube & Wii Core (64-bit):** Downloadable on demand (`arm64-v8a` & `x86_64`) with Vulkan & OpenGL rendering, `1x`–`6x` internal resolution scaling (up to 4K), Ubershaders & async shader compilation modes, CPU clock override, `.m3u` multi-disc support, save states, rumble and 6 Wii controller profiles (**Wiimote + Nunchuk**, **Sideways / Upright Wiimote**, **Classic Controller / Pro**, **GameCube Pad**) with touch & stick **Wiimote IR Pointer** support.
* **Vita3K PS Vita Core (64-bit):** Downloadable on demand (`arm64-v8a` & `x86_64`), Vulkan 1.1 only (Android 9+). Needs your own PS Vita firmware (system, preinstalled and font `.pup` files, imported from **Settings → System & Cores → BIOS**) and All files access. Runs `.vpk`, NoNpDrm `.zip`, `.pkg` (with its license next to it) and extracted game folders, straight from the file or installed. No save states: save inside the game. Multi-touch, rear touch (hold **Rear**) and motion controls.
* **ARMSX2 PlayStation 2 Core (ARM64):** Downloadable on demand (`arm64-v8a` only), Android 9+. Vulkan by default (OpenGL is much slower), `1x`–`4x` internal resolution, widescreen and no-interlacing patches, `.m3u` multi-disc support, save states, rumble and up to 4 players with the Multitap. Needs PS2 BIOS imported from **Settings → System & Cores → BIOS**.
* **Azahar 3DS Core (ARM64):** Downloadable on demand alongside Citra with Vulkan by default, save states (slots, quick save, autosave), microphone support, 1x–18x resolution scaling and automatic in-game save sharing with Citra.
* **3DS NAND & Sysdata Importer:** Import 3DS `nand` / `sysdata` dumps (`.zip`, `.7z`, standalone `shared_font.bin` or unzipped folders) from **Settings → System & Cores → BIOS**, **Nintendo 3DS Core Settings** or in-game **Pause Menu → Settings** with readiness inspection for Software Keyboard applets and Shared Font.
* **3DS System Nickname Editor:** Set a custom 3DS nickname (up to 10 characters) directly from in-game **Pause Menu → Settings** or **Settings → System & Cores → Core Settings → Nintendo 3DS** for HLE keyboard prompts when no NAND dump is installed instead of defaulting to `CITRA`.

---

### ⚙️ 14. Core Settings, Export/Import & Per-Core Factory Reset

* **Core Manager & In-App Core Updater:** Switch cores per system and update any of the 40 managed cores directly from **Settings → System & Cores → Core Manager** (**Switch Cores** & **Updates** tabs), backed by `AlphaLemuroidCores` with SHA-256 verification, **What's new** upstream changelogs, **Update all**, **Revert** to bundled, **Delete** for downloadable cores and automatic stale-override cleanup on app upgrades.
* **On-Demand Core Downloads:** All 40 cores are downloaded on demand from `AlphaLemuroidCores` GitHub Releases instead of being bundled inside the APK, reducing the app from 95 MB (`arm64-v8a`) to a single universal APK of 34.3 MB (32.7 MiB). Open the app once with internet after installing or updating to download the cores your games need from the **Download cores** dialog or the **All cores** tab in Core Manager.
* **Core Settings:** Inspect and edit options for any installed core directly from **Settings → System & Cores → Core Settings** without launching a game.
* **nano_j2me Java Phone Core:** `2x`–`4x` upscaling with Smooth, Pixel art and FSR filters, screen sizes from `128x128` to `480x800` or a custom size, 11 phone models (Nokia, Sony Ericsson, Motorola, Samsung and Siemens), the Android keyboard for text fields and optional **Soft key names** that show the left and right key below the game and assign them like J2ME Loader.
* **Core Settings Export & Import:** Export per-core or all-core configurations (core variables, controller layouts, renderer presets, per-game overrides and 3DS nickname) to `.json` files and restore them with **Replace** or **Merge** modes.
* **Per-Core Factory Reset:** Reset any core (or all cores) back to factory defaults—clearing core options, controller configs and renderer overrides—without losing saves or app data.

---

### 📝 15. In-App Live Logging & Diagnostics Export

* **On-Demand Session Logging:** Start or stop **In-app logging** under **Settings → System & Cores → Advanced → Diagnostics & Logs** to record both app logs and native C++/JNI (`LibretroDroid`) logs, with an optional **Verbose** mode for frame, VFS and GLES debug traces.
* **Live Log Console & Crash Capture:** Inspect real-time logs with **Errors**, **Warn+**, **Native** and **App** filters, text search, copy, clear and automatic uncaught game-crash logging.
* **One-Tap Log & Diagnostics Export:** Share or save `.zip` diagnostic archives containing app logs, native logs, logcat output and device/emulator details straight from the Live logs screen.

---

### 📺 16. Android TV Support

* **Storage & Data Folder:** Manage multiple ROM folders and **Change / Reset Data Folder** directly in TV Settings with D-pad migration dialogs.
* **Core Manager & On-Demand Downloads:** Missing-core downloads on launch or after library scans, plus a full **Core Manager** in TV Settings.
* **Graphics API & Core Options:** Switch **Graphics API** (`Default` / `OpenGL` / `Vulkan`), edit **All Core Options** and reset core options from the TV pause menu.
* **Game Speed & Rewind:** Full **Game Speed** (`0.25x`–`10x`) and **Rewind** support on Android TV.

---

## 🕹️ Supported Systems (46)

If you organize ROMs by folder, name each folder using the Folder column under **Systems & File Types** below. Cartridge ROMs and Arcade `.zip` ROMs (**MAME 2003-Plus** & **FBNeo**) are detected automatically in any folder, while Disc games need their matching folder name to scan properly.

> **Tip:** For faster loading of big size ROMS like GameCube, Wii, PS2, Dreamcast, Saturn, PSX, PSP and Sega CD games, keep ROMs in uncompressed or native disc formats (.rvz, .wbfs, .gcz, .chd, .iso, .pbp, .cue/.bin, .gdi) rather than .zip or .7z archives to skip extraction and also save cache space.

### Systems & File Types

| System | Folder | Extensions |
|:---|:---|:---|
| **Nintendo Entertainment System (NES)** | `nes` | `.nes`, `.zip`, `.7z` |
| **Super Nintendo (SNES)** | `snes` | `.sfc`, `.smc`, `.fig`, `.bs`, `.zip`, `.7z` |
| **Game Boy (GB)** | `gb` | `.gb`, `.zip`, `.7z` |
| **Game Boy Color (GBC)** | `gbc` | `.gbc`, `.zip`, `.7z` |
| **Game Boy Advance (GBA)** | `gba` | `.gba`, `.zip`, `.7z` |
| **Nintendo 64 (N64)** | `n64` | `.n64`, `.z64`, `.zip`, `.7z` |
| **Nintendo DS (NDS)** | `nds` | `.nds`, `.zip`, `.7z` |
| **Nintendo 3DS (3DS)** | `3ds` | `.3ds`, `.cci`, `.cxi`, `.zip`, `.7z` |
| **Nintendo GameCube (GC)** | `gamecube` / `gc` | `.iso`, `.gcm`, `.rvz`, `.wia`, `.gcz`, `.ciso`, `.tgc`, `.dol`, `.elf`, `.m3u`, `.zip`, `.7z` |
| **Nintendo Wii** | `wii` | `.iso`, `.wbfs`, `.rvz`, `.wia`, `.gcz`, `.ciso`, `.wad`, `.dol`, `.elf`, `.m3u`, `.zip`, `.7z` |
| **Sega Genesis / Mega Drive** | `md` | `.gen`, `.smd`, `.md`, `.zip`, `.7z` |
| **Sega 32X** | `32x` | `.32x`, `.bin`, `.md`, `.zip`, `.7z` |
| **Sega Master System (SMS)** | `sms` | `.sms`, `.zip`, `.7z` |
| **Sega SG-1000** | `sg1000` | `.sg`, `.bin`, `.rom`, `.zip`, `.7z` |
| **Sega Game Gear (GG)** | `gg` | `.gg`, `.zip`, `.7z` |
| **Sega CD (SCD)** | `scd` | `.cue`, `.iso`, `.chd`, `.zip`, `.7z` |
| **Sega Saturn** | `saturn` | `.chd`, `.cue`, `.iso`, `.m3u`, `.zip`, `.7z` |
| **Sega Dreamcast** | `dreamcast` | `.chd`, `.cdi`, `.gdi`, `.cue`, `.m3u`, `.zip`, `.7z` |
| **Sony PlayStation (PSX)** | `psx` | `.chd`, `.pbp`, `.cue`, `.iso`, `.m3u`, `.zip`, `.7z` |
| **Sony PlayStation 2 (PS2)** | `ps2` | `.iso`, `.chd`, `.cso`, `.zso`, `.cue`/`.bin`, `.img`, `.mdf`, `.m3u`, `.elf`, `.zip`, `.7z` |
| **Sony PlayStation Portable (PSP)** | `psp` | `.iso`, `.cso`, `.pbp`, `.chd`, `.zip`, `.7z` |
| **Sony PlayStation Vita** | `psvita` | `.vpk`, `.zip`, `.pkg`, game folder (`eboot.bin`) |
| **Arcade (FBNeo)** | `fbneo` | `.zip` |
| **Arcade (MAME 2003-Plus)** | `mame2003plus` | `.zip` |
| **Atari 2600** | `atari2600` | `.a26`, `.zip`, `.7z` |
| **Atari 5200** | `atari5200` | `.a52`, `.bin`, `.zip`, `.7z` |
| **Atari 7800** | `atari7800` | `.a78`, `.bin`, `.zip`, `.7z` |
| **Atari 8-bit** | `atari800` | `.atr`, `.atx`, `.xfd`, `.dcm`, `.xex`, `.car`, `.cas`, `.com`, `.bin`, `.rom`, `.m3u`, `.zip`, `.7z` |
| **Atari Lynx** | `lynx` | `.lnx`, `.zip`, `.7z` |
| **PC Engine / TurboGrafx-16** | `pce` | `.pce`, `.bin`, `.zip`, `.7z` |
| **PC Engine CD / TurboGrafx-CD** | `pcecd` | `.chd`, `.cue`, `.ccd`, `.m3u`, `.zip`, `.7z` |
| **PC Engine SuperGrafx** | `sgx` | `.sgx`, `.pce`, `.zip`, `.7z` |
| **Neo Geo Pocket / Color** | `ngp` / `ngc` | `.ngp`, `.ngc`, `.npc`, `.zip`, `.7z` |
| **WonderSwan / Color** | `ws` / `wsc` | `.ws`, `.wsc`, `.zip`, `.7z` |
| **Virtual Boy** | `vb` | `.vb`, `.vboy`, `.bin`, `.zip`, `.7z` |
| **Pokémon mini** | `pokemini` | `.min`, `.zip`, `.7z` |
| **Vectrex** | `vectrex` | `.vec`, `.bin`, `.zip`, `.7z` |
| **ColecoVision** | `coleco` | `.col`, `.cv`, `.bin`, `.rom`, `.zip`, `.7z` |
| **3DO Interactive Multiplayer** | `3do` | `.chd`, `.iso`, `.cue`, `.bin`, `.zip`, `.7z` |
| **Atari Jaguar** | `atarijaguar` | `.j64`, `.jag`, `.abs`, `.cof`, `.rom`, `.bin`, `.prg`, `.cue`, `.cdi`, `.chd`, `.zip`, `.7z` |
| **MSX / MSX2** | `msx` / `msx2` | `.mx1`, `.mx2`, `.ri`, `.rom`, `.dsk`, `.cas`, `.m3u`, `.zip`, `.7z` |
| **MS-DOS** | `dos` | `.dosz` |
| **Java Phones (J2ME)** | `j2me` | `.jar`, `.zip`, `.7z` (optional companion `.jad`) |

### Cores & Features

| System | Core | Rewind | Fast Forward | Achievements | Cheats |
|:---|:---|:---:|:---:|:---:|:---:|
| **Nintendo Entertainment System (NES)** | [fceumm](https://docs.libretro.com/library/fceumm/) | ✅ | ✅ | ✅ | ✅ |
| **Super Nintendo (SNES)** | [snes9x](https://docs.libretro.com/library/snes9x/) | ✅ | ✅ | ✅ | ✅ |
| **Game Boy (GB)** | [gambatte](https://docs.libretro.com/library/gambatte/) | ✅ | ✅ | ✅ | ✅ |
| **Game Boy Color (GBC)** | [gambatte](https://docs.libretro.com/library/gambatte/) | ✅ | ✅ | ✅ | ✅ |
| **Game Boy Advance (GBA)** | [mgba](https://docs.libretro.com/library/mgba/) | ✅ | ✅ | ✅ | ✅ |
| **Nintendo 64 (N64)** | [mupen64plus](https://docs.libretro.com/library/mupen64plus/) | ❌ | ✅ | ✅ | ✅ |
| **Nintendo DS (NDS)** | [desmume](https://docs.libretro.com/library/desmume/) / [melonDS](https://docs.libretro.com/library/melonds/) | ❌ | ✅ | ✅ | ✅ |
| **Nintendo 3DS (3DS)** | [Citra](https://docs.libretro.com/library/citra/) / [Azahar](https://github.com/azahar-emu/azahar) | ❌ | ✅ | ❌ | ✅ |
| **Nintendo GameCube (GC)** | [Dolphin](https://docs.libretro.com/library/dolphin/) (64-bit only) | ❌ | ✅ | ✅ | ✅ |
| **Nintendo Wii** | [Dolphin](https://docs.libretro.com/library/dolphin/) (64-bit only) | ❌ | ✅ | ✅ | ✅ |
| **Sega Genesis / Mega Drive** | [genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/) | ✅ | ✅ | ✅ | ✅ |
| **Sega 32X** | [picodrive](https://docs.libretro.com/library/picodrive/) | ✅ | ✅ | ✅ | ✅ |
| **Sega Master System (SMS)** | [genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/) | ✅ | ✅ | ✅ | ✅ |
| **Sega SG-1000** | [gearsystem](https://docs.libretro.com/library/gearsystem/) | ✅ | ✅ | ✅ | ✅ |
| **Sega Game Gear (GG)** | [genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/) | ✅ | ✅ | ✅ | ✅ |
| **Sega CD (SCD)** | [genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/) | ✅ | ✅ | ✅ | ✅ |
| **Sega Saturn** | [yabasanshiro](https://docs.libretro.com/library/yabasanshiro/) | ✅ | ✅ | ❌ | ✅ |
| **Sega Dreamcast** | [flycast](https://docs.libretro.com/library/flycast/) | ❌ | ✅ | ✅ | ❌ |
| **Sony PlayStation (PSX)** | [PCSX-ReARMed](https://docs.libretro.com/library/pcsx_rearmed/) / [SwanStation](https://docs.libretro.com/library/swanstation/) | ✅ * | ✅ | ✅ | ✅ |
| **Sony PlayStation 2 (PS2)** | [ARMSX2](https://github.com/BetterCallShiv/ARMSX2) (arm64-v8a only) | ❌ | ✅ | ✅ | ✅ |
| **Sony PlayStation Portable (PSP)** | [ppsspp](https://docs.libretro.com/library/ppsspp/) | ❌ | ✅ | ✅ | ✅ |
| **Sony PlayStation Vita** | [Vita3K](https://github.com/WizzardSK/vita3k-libretro) (64-bit only) | ❌ | ✅ | ❌ | ❌ |
| **Arcade (FBNeo)** | [fbneo](https://github.com/libretro/FBNeo/) | ✅ | ✅ | ✅ | ❌ |
| **Arcade (MAME 2003-Plus)** | [mame2003_plus](https://docs.libretro.com/library/mame2003_plus/) | ✅ | ✅ | ❌ | ❌ |
| **Atari 2600** | [stella](https://docs.libretro.com/library/stella/) | ✅ | ✅ | ✅ | ❌ |
| **Atari 5200** | [a5200](https://docs.libretro.com/library/a5200/) | ✅ | ✅ | ❌ | ❌ |
| **Atari 7800** | [prosystem](https://docs.libretro.com/library/prosystem/) | ✅ | ✅ | ✅ | ❌ |
| **Atari 8-bit** | [atari800](https://docs.libretro.com/library/atari800/) | ✅ | ✅ | ❌ | ❌ |
| **Atari Lynx** | [handy](https://docs.libretro.com/library/handy/) | ✅ | ✅ | ✅ | ❌ |
| **PC Engine / TurboGrafx-16** | [beetle_pce_fast](https://docs.libretro.com/library/beetle_pce_fast/) | ✅ | ✅ | ✅ | ❌ |
| **PC Engine CD / TurboGrafx-CD** | [beetle_pce_fast](https://docs.libretro.com/library/beetle_pce_fast/) | ✅ | ✅ | ✅ | ❌ |
| **PC Engine SuperGrafx** | [beetle_supergrafx](https://docs.libretro.com/library/beetle_supergrafx/) | ✅ | ✅ | ✅ | ✅ |
| **Neo Geo Pocket / Color** | [mednafen_ngp](https://docs.libretro.com/library/beetle_neopop/) | ✅ | ✅ | ✅ | ❌ |
| **WonderSwan / Color** | [beetle_cygne](https://docs.libretro.com/library/beetle_cygne/) | ✅ | ✅ | ✅ | ❌ |
| **Virtual Boy** | [beetle_vb](https://docs.libretro.com/library/beetle_vb/) | ✅ | ✅ | ✅ | ❌ |
| **Pokémon mini** | [pokemini](https://docs.libretro.com/library/pokemini/) | ✅ | ✅ | ✅ | ❌ |
| **Vectrex** | [vecx](https://docs.libretro.com/library/vecx/) | ✅ | ✅ | ✅ | ❌ |
| **ColecoVision** | [gearcoleco](https://docs.libretro.com/library/gearcoleco/) | ✅ | ✅ | ✅ | ❌ |
| **3DO Interactive Multiplayer** | [opera](https://docs.libretro.com/library/opera/) | ✅ | ✅ | ✅ | ❌ |
| **Atari Jaguar** | [virtualjaguar](https://docs.libretro.com/library/virtualjaguar/) | ✅ | ✅ | ✅ | ❌ |
| **MSX / MSX2** | [bluemsx](https://docs.libretro.com/library/bluemsx/) | ✅ | ✅ | ✅ | ❌ |
| **MS-DOS** | [dosbox_pure](https://docs.libretro.com/library/dosbox_pure/) | ❌ | ✅ | ❌ | ❌ |
| **Java Phones (J2ME)** | [nano_j2me](https://github.com/BetterCallShiv/nano_j2me) | ❌ | ✅ | ❌ | ❌ |

\* PCSX-ReARMed only.

Achievements need a [RetroAchievements](https://retroachievements.org) account. Rewind and cheats are off in Hardcore Mode.

---

## 🔐 Supported BIOS Files

Place BIOS files directly in any configured **ROM folder** (for example inside `coleco/`, `scd/`, `saturn/` or the root ROM directory) or inside a .zip / .7z archive then tap **Rescan** in Settings or import individual BIOS files / archives (including PS Vita `.pup` files and archives inside archives) directly using the file picker in **Settings → BIOS** (and from the missing-BIOS recovery screen). AlphaLemuroid automatically matches supported BIOS files by **CRC32** first (fallback to filename/aliases) and copies them into its system directory.

You can check which BIOS files are active anytime under **Settings → BIOS**. You can also import optional **Nintendo 3DS NAND & Sysdata** backups (`.zip`, `.7z`, `.bin` or unzipped folders) there, in **Nintendo 3DS Core Settings** or in-game via **Pause Menu → Settings** to enable LLE applets like the on-screen keyboard.

| System | Status | File Names | CRC32 | MD5 |
|---|---|---|---|---|
| **Atari 5200** | Optional (Internal Altirra OS fallback) | `5200.rom` (or `atari5200.rom`, `atari5200.bin`, `5200.bin`) | `4248D3E3` | `281F20EA4320404EC820FB7EC0693B38` |
| **Atari 8-bit** | Optional (Built-in AltirraOS & BASIC fallback) | `ATARIXL.ROM` (also `ATARIOSB.ROM`, `ATARIOSA.ROM`, `ATARIBAS.ROM`, `BB01R4_OS.ROM`, `XEGAME.ROM`) | `1F9CD270` | `06DAAC977823773A3EEA3422FD26A703` |
| **MSX / MSX2** | Optional (Built-in C-BIOS for cartridges; required for `.dsk` floppies) | `MSX.rom`, `MSX2.rom`, `MSX2EXT.rom`, `PHILIPSDISK.rom`, `PANASONICDISK.rom` (also `MSX2P.rom`, `MSX2PEXT.rom`, `MSX2PMUS.rom`, `XBASIC2.rom`, `KANJI.rom`, `MSXKANJI.rom`, `MOONSOUND.rom`) | `A317E6B4` | `364A1A579FE5CB8DBA54519BCFCDAC0D` |
| **3DO** | Optional (Built-in Opera Boot HLE) | `panafz1.bin` (also `panafz10.bin`, `panafz10-norsa.bin`, `panafz10e-anvil.bin`, `goldstar.bin`, `panafz1j.bin`, `sanyotry.bin`) | `C8C8FF89` | `F47264DD47FE30F73AB3C010015C155B` |
| **Atari Lynx** | Required | `lynxboot.img` | `0D973C9D` | `FCD403DB69F54290B51035D82F835E7B` |
| **PC Engine CD** | Required | `syscard3.pce` | `6D9A73EF` | `38179DF8F4AC870017DB21EBCBF53114` |
| **ColecoVision** | Required | `colecovision.rom` (or `coleco.rom`, `os7.u2`, `colecovision.bin`, `coleco.bin`) | `3AA93EF3` | `2C66F5911E5B42B8EBE113403548EEE7` |
| **Sega CD** | Required (by ROM region) | `bios_CD_U.bin` | `C6D10268` | `2EFD74E3232FF260E371B99F84024F7F` |
| **Sega CD** | Required (by ROM region) | `bios_CD_E.bin` | `529AC15A` | `E66FA1DC5820D254611FDCDBA0662372` |
| **Sega CD** | Required (by ROM region) | `bios_CD_J.bin` | `9D2DA8F2` | `278A9397D192149E84E820AC621A8EDD` |
| **Sega Saturn** | Any 1 of 3 (or HLE) | `mpr-17933.bin` | `4AFCF0FA` | `3240872C70984B6CBFDA1586CAB68DBE` |
| **Sega Saturn** | Any 1 of 3 (or HLE) | `sega_101.bin` | `224B752C` | `85EC9CA47D8F6807718151CBCCA8B964` |
| **Sega Saturn** | Any 1 of 3 (or HLE) | `saturn_bios.bin` | `2ABA43C2` | `AF5828FDFF51384F99B3C4926BE27762` |
| **Sega Dreamcast** | Optional (Recommended) | `dc_boot.bin` | `89F2B1A1` | `E10C53C2F8B90BAB96EAD2D368858623` |
| **Sega Dreamcast** | Optional (Recommended) | `dc_flash.bin` | `C611B498` | `0A93F7940C455905BEA6E392DFDE92A4` |
| **Nintendo DS** | Optional | `bios7.bin` | `1280F0D5` | `DF692A80A5B1BC90728BC3DFC76CD948` |
| **Nintendo DS** | Optional | `bios9.bin` | `2AB23573` | `A392174EB3E572FED6447E956BDE4B25` |
| **Nintendo DS** | Optional | `nds_firmware.bin` (or `firmware.bin`, `firmware.rom`) | `945F9DC9` | `E45033D9B0FA6B0DE071292BBA7C9D13` |
| **Nintendo GameCube** | Optional (Used when **Skip BIOS boot intro** is disabled; matched by CRC32) | `IPL.bin` (USA/Japan) | `86573808` | `B17148254A5799684C7D783206504926` |
| **Nintendo GameCube** | Optional (Used when **Skip BIOS boot intro** is disabled; matched by CRC32) | `IPL.bin` (Europe) | `AD1B7F16` | `DB92574CAAB77A7EC99D4605FD6F2450` |
| **Sony PlayStation (PSX)** | Optional (Recommended) | `scph101.bin` | `171BDCEC` | `6E3735FF4C7DC899EE98981385F6F3D0` |
| **Sony PlayStation (PSX)** | Optional (Recommended) | `scph7001.bin` | `502224B6` | `1E68C231D0896B7EADCAD1D7D8E76129` |
| **Sony PlayStation (PSX)** | Optional (Recommended) | `scph5501.bin` | `8D8CB7E4` | `490F666E1AFB15B7362B406ED1CEA246` |
| **Sony PlayStation (PSX)** | Optional (Recommended) | `scph5500.bin` | `FF3EEB8C` | `8DD7D5296A650FAC7319BCE665A6A53C` |
| **Sony PlayStation (PSX)** | Optional (Recommended) | `scph5502.bin` | `D786F0B9` | `32736F17079D0B2B7024407C39BD3050` |
| **Sony PlayStation (PSX)** | Optional (Recommended) | `scph1001.bin` | `37157331` | `924E392ED05558FFDB115408C263DCCF` |
| **Sony PlayStation (PSX)** | Optional (Recommended) | `psxonpsp660.bin` | `5660F34F` | `C53CA5908936D412331790F4426C6C33` |
| **Sony PlayStation 2 (PS2)** | Required (any 1 region, the BIOS of the game's region is preferred; matched by file content, any file name or version) | `ps2-usa.bin`, `ps2-europe.bin`, `ps2-japan.bin`, `ps2-asia.bin` (names after the import) | varies | varies |
| **Sony PlayStation Vita** | Required (matched by file header, any file name or version; hashes vary by version) | `firmware.pup` (System Firmware, Sony's `PSVUPDAT.PUP`) | `39075D41` | `F2C7B12FE85496EC88A0391B514D6E3B` |
| **Sony PlayStation Vita** | Required (matched by file header, any file name or version; hashes vary by version) | `preinst.pup` (Preinstalled Package, Sony's `PSP2UPDAT.PUP`) | `90A23107` | `EFD1EF6C1CC2FE92E72E9E783E421237` |
| **Sony PlayStation Vita** | Required (matched by file header, any file name or version; hashes vary by version) | `font.pup` (Font Package) | `C0C3A1FE` | `8B5F60B56C3DA8365B973DBA570C53A5` |

---

## 🛠️ Building from Source

### Prerequisites
* Android Studio Ladybug | 2024.2.1 or newer
* Android SDK (API Level 35) & NDK (26.1.10909125)
* JDK 17

### Build Commands
Clone the repository with submodules:
```bash
git clone --recurse-submodules https://github.com/BetterCallShiv/AlphaLemuroid.git
cd AlphaLemuroid
```

Build the debug APK:
```bash
./gradlew :lemuroid-app:assembleFreeDynamicDebug
```

Build the release APK:
```bash
./gradlew :lemuroid-app:assembleFreeDynamicRelease
```
The bundled-cores variant (`./gradlew :lemuroid-app:assembleFreeBundleRelease`) remains available as a fallback.

---

## 🤝 Acknowledgements & Credits

* **[Swordfish90](https://github.com/Swordfish90)** for the original [Lemuroid](https://github.com/Swordfish90/Lemuroid) and [LibretroDroid](https://github.com/Swordfish90/LibretroDroid) projects.
* **[RetroAchievements](https://retroachievements.org)** for their amazing [rcheevos](https://github.com/RetroAchievements/rcheevos) library.
* **[libretro/glsl-shaders](https://github.com/libretro/glsl-shaders)** contributors for the open-source CRT, handheld, interpolation, vector-smoothing and temporal shader algorithms ported to mobile GLSL ES.
* **[Libretro](https://www.libretro.com/)** and core maintainers for cross-platform emulation backends.
* **[Hasheous](https://hasheous.org/)**, **[ScreenScraper](https://www.screenscraper.fr/)** and **[IGDB](https://www.igdb.com/)** for ROM identification, metadata and media assets.
* Community cheat, patch & driver projects: **[PCSX2/pcsx2_patches](https://github.com/PCSX2/pcsx2_patches)**, **[xs1l3n7x/pcsx2_cheats_collection](https://github.com/xs1l3n7x/pcsx2_cheats_collection)**, **[shadowninja826/pcsx2_pnach_cheats](https://github.com/shadowninja826/pcsx2_pnach_cheats)**, **[Saramagrean/CWCheat-Database-Plus-](https://github.com/Saramagrean/CWCheat-Database-Plus-)**, **[Reshiban/60FPS-AR-CHEATS-3DS](https://github.com/Reshiban/60FPS-AR-CHEATS-3DS)**, **[FlagBrew/Sharkive](https://github.com/FlagBrew/Sharkive)**, **[JourneyOver/CTRPF-AR-CHEAT-CODES](https://github.com/JourneyOver/CTRPF-AR-CHEAT-CODES)**, **[codes.rc24.xyz](https://codes.rc24.xyz/)**, **[SpaceXCheeseWheel/GeckoArchive](https://github.com/SpaceXCheeseWheel/GeckoArchive)** and **[bylaws/libadrenotools](https://github.com/bylaws/libadrenotools)**.


---

## ⭐ Star History

<a href="https://www.star-history.com/?repos=BetterCallShiv%2FAlphaLemuroid&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=BetterCallShiv/AlphaLemuroid&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=BetterCallShiv/AlphaLemuroid&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=BetterCallShiv/AlphaLemuroid&type=date&legend=top-left" />
 </picture>
</a>





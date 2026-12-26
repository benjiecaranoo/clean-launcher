# Clean Launcher

A minimal, icon-forward Android home screen built with Kotlin + Jetpack Compose.
No feeds, no widgets, no bloat: a clock, your pinned apps, a dock, and a searchable drawer.

## Features

- **Home screen** — large clock and date over your system wallpaper, with a grid of pinned apps.
- **Notification badges** — the little red count on an icon, the way iOS shows unread notifications. Settings has a shortcut to the notification access page.
- **Dock** — one app per grid column, resolved automatically (phone, messages, browser, camera, then pinned/alphabetical). Drag a home icon onto it to replace or swap a slot, and drag dock icons sideways to reorder them.
- **App drawer** — swipe up anywhere on the home screen (or tap the search pill) for every installed app, with instant search.
- **Drag to reorder** — long-press a home icon, then drag: it follows your finger and the other icons shift out of the way live. Drop it over the dock to place it there. The new order is saved on release.
- **Auto-arrange** — Settings → "Sort home apps A–Z" re-sorts the pinned grid in one tap.
- **Long-press actions** — long-press without moving to get the action sheet: add/remove from home, hide from the drawer, app info, uninstall.
- **Drag into a folder** — long-press an icon and drop it on a folder: the folder lights up under your finger and the icon moves in. It works across pages too.
- **Folders** — long-press an app and pick *Put in a new folder*: the folder takes the app's place on the grid and shows its apps on the tile. Tap a folder to open it, rename it, or delete it (its apps go back to the grid).
- **Custom names** — long-press an app and pick *Rename* to give it a name of your own; *Reset name* puts the system name back.
- **Hidden apps** — hide apps from the drawer; manage them in Settings.
- **Settings** — light/dark theme, clock on/off, app labels on/off, 3/4/5 columns, small/medium/large icons. All persisted.
- **Smooth scrolling** — icons are decoded once at 64dp, cached in a snapshot-state map, and preloaded in the background with bounded parallelism, so scrolling the drawer never decodes on demand.
- **Live refresh** — apps installed or removed while the launcher is running show up on the next resume.

## Build and run

Requirements: Android Studio (Ladybug or newer), JDK 17, Android SDK 35.

1. Open this folder in Android Studio and let Gradle sync.
2. Run the `app` configuration on a device or emulator (API 26+).
3. Press the Home button and choose **Clean Launcher**, or set it in Settings → Apps → Default apps → Home app.

To build from the command line:

```bash
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk (minified, ~1.2 MB)
```

Release builds are signed with the key in `keystore.properties` (kept out of git; see
`.gitignore`). Without that file the build falls back to the default debug key. Without a
stable key every build gets a new signature and cannot upgrade an installed copy.

The Gradle wrapper JAR is not committed; Android Studio generates it on first sync
(or run `gradle wrapper` once).

Build an installable copy that never collides with an existing install:

```bash
./gradlew assembleDebug -PaltPackage=com.cleanlauncher.home
```



- **Fits the screen** — the home grid follows the height of the screen: in landscape, or with a large
  accessibility font, the pages get shorter instead of clipping a row of icons.
- **Durable writes** — the home layout is written straight through, so a crash right after a drag
  cannot lose the order you just built.

## Robustness

- **Unit tests** — `./gradlew testDebugUnitTest` runs the JVM tests for the home-screen
  ordering rules (`HomeOrdering`) and the drop-slot maths (`PageSlots`). They need no
  device or emulator.
- **Continuous integration** — `.github/workflows/build.yml` runs the tests and the release
  build on every push and pull request, and uploads the APK as a build artifact.
- **Crash fallback** — uncaught exceptions are counted. After three failed starts the
  launcher comes up in **safe mode**: a plain, working list of your apps, with a button to
  try the full launcher again. A launcher that survives a few seconds is forgiven one
  crash, so three crashes spread over months never trigger safe mode.
- **Reset** — Settings → *Reset launcher* wipes the home screen, the dock, the hidden apps
  and all settings, after a confirmation dialog.
- **Rotation and configuration changes** — the activity handles orientation, size and
  density changes itself, so rotating the phone never restarts the launcher.
- **Accessibility** — every home icon exposes its name and its tap / long-press actions
  to TalkBack, and the icon no longer announces the label twice.

## Project layout

```
app/src/main/
├── AndroidManifest.xml              HOME intent filter + package-visibility queries
├── res/                             strings, wallpaper theme, adaptive launcher icon
└── java/com/cleanlauncher/
    ├── MainActivity.kt              edge-to-edge host, refreshes on resume
    ├── LauncherViewModel.kt         state, pinning/hiding rules, icon preload
    ├── LauncherUiState.kt
    ├── data/AppRepository.kt        PackageManager access, icon cache, dock resolution
    ├── data/CrashTracker.kt         crash counter that triggers safe mode
    ├── data/FolderStore.kt           the folders on the home screen
    ├── data/HomeFolders.kt            folder + name rules (unit tested)
    ├── data/LabelStore.kt            names the user gave to apps
    ├── data/HomeOrdering.kt         social-first + dock rules (unit tested)
    ├── data/PinnedAppsStore.kt      pinned apps (SharedPreferences)
    ├── data/SettingsStore.kt        appearance settings + hidden apps
    ├── model/AppEntry.kt
    └── ui/
        ├── LauncherApp.kt           theme, drawer/settings navigation, action sheet host
        ├── HomeScreen.kt            clock, pinned grid, search pill, dock
        ├── AppDrawer.kt             searchable grid
        ├── AppActionSheet.kt        long-press menu
        ├── SettingsScreen.kt        appearance, layout, hidden apps, reset
        ├── FolderScreen.kt          an opened folder
        ├── FolderDialogs.kt          the name dialogs for folders and apps
        ├── LoadFailedScreen.kt      recovery screen when the app list cannot be read
        ├── SafeModeHome.kt          plain list shown after repeated crashes
        ├── components/              AppIconTile, DraggableAppTile, ClockHeader
        └── theme/                   palettes, colour schemes, IconSize
```

```
app/src/test/java/com/cleanlauncher/   JVM unit tests (HomeOrdering, HomeFolders, PageSlots)
```

## Design notes

- The home grid deliberately does not scroll (pinned apps are capped at five rows), so the swipe-up gesture works everywhere on screen.
- Grid-to-dock drops are tested against the dock's root bounds while the finger moves; a drop copies the app to the dock and leaves the home pin in place.
- Home tiles use one hand-rolled gesture (tap / long-press-release / long-press-drag) instead of stacking `combinedClickable` with a drag detector, so nothing fights over the pointer. Dock tiles keep the simpler tappable version.
- Drag state reads are done inside the gesture callbacks, because those lambdas outlive the composition that created them.
- The window is transparent over the system wallpaper; a vertical scrim keeps labels readable in dark mode, and a light scrim washes it in light mode.
- Minimum SDK 26, target SDK 35, Material 3 with fixed dark and light schemes (no dynamic colour).

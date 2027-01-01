# MagicOS 11 wallpaper patch

Honor's wallpaper page (`Settings > Home screen & style > Wallpapers`) is empty without internet: it shows only
"No Internet connection". This patch for `HnThemeManager.apk` 20.0.11.330 (MagicOS 11, Android 17) keeps wallpapers
that are stored on the phone on that page at all times.

| | Stock app | With this patch |
|---|---|---|
| Offline | "No Internet connection" only, no page title | `Stock` and `Taro's Pick` rows, the notice below them |
| `Themes > Me > Customize` | theme packages and downloads | also the green wallpaper |
| Online | Honor's rows | the two local rows, then all of Honor's rows |
| Applying | Honor's editor | the same editor: Lock screen, Home screen or both |

The rows use the page's own row type, so size, corners and swiping are the same as in the online rows.

## How it works

- `src/.../OfflineWallpapers.java` is the whole feature. `build.py` adds six small calls to it in the app's smali.
- `Themes > Me > Customize` lists only theme packages and downloads. The same class adds the wallpapers that are plain
  image files, such as the green one, to that list, and opens them in the editor.
- Cards show 360x720 thumbnails. The full image is opened only when you tap a card.
- Wallpapers inside Honor's theme packages (`.hwt`) are listed in place and unpacked to the app's cache when tapped.
- The rows come from `/product_h/etc/wallpaper/offline_index.tsv`, one card per line, separated by tabs:

  ```
  stock|pick <TAB> image or .hwt path <TAB> file inside the .hwt, or empty <TAB> thumbnail path
  ```

- `build_assets.py` makes the thumbnails, the index and a dark green version of the default wallpaper. The green version
  is made in OKLab: brightness structure, grain and the warm rim light stay, the blue-grey light turns green.

No Honor artwork and no other artwork is included here. Use your own images and the theme packages of your own phone.

## Build

You need Python 3 with NumPy and Pillow, a JDK, the Android SDK (platform 36 or newer), baksmali, smali and a signing key.

```bash
export ANDROID_SDK=... BAKSMALI=baksmali.jar SMALI=smali.jar
export KEYSTORE=... KEY_ALIAS=... KEYSTORE_PASS=... KEY_PASS=...
python3 build.py STOCK_HnThemeManager.apk HnThemeManager.apk
python3 build_assets.py --themes THEMES_FOLDER --picks YOUR_IMAGES --out assets
```

The build stops if an anchor is not found exactly once, or if the added code uses a class, field or method that the app
does not have. Another app version therefore fails to build instead of crashing on the phone.

## Dark green default wallpaper

Two scripts make a green version of Honor's orange dual-orb wallpaper and turn it into the theme of the first start:

```bash
python3 build_green_orbs.py ORANGE_ORBS.jpg orbs_square.jpg
python3 build_default_theme.py Glory.hwt orbs_square.jpg assets
```

The second script writes `Emerald.hwt`, `green_orbs.jpg` (1200x2670, orbs exactly in the middle) and `green_orbs_thumb.jpg`.

1. Copy `green_orbs.jpg` to `/product_h/wallpaper/`, the thumbnail to `/product_h/etc/wallpaper/thumbs/green_orbs.jpg`
   and `Emerald.hwt` to `/product_h/region_comm/china/themes/`.
2. Put this line first in `offline_index.tsv`, so the wallpaper is the first card in the `Stock` row:

   ```
   stock<TAB>/product_h/wallpaper/green_orbs.jpg<TAB><TAB>/product_h/etc/wallpaper/thumbs/green_orbs.jpg
   ```

3. In `/product_h/region_comm/china/xml/settings_defaults.xml` set `hn_def_theme` to
   `/product_h/region_comm/china/themes/Emerald.hwt`. MagicOS reads it when user data is new, so a factory reset brings
   the green wallpaper back. A phone that is already set up keeps its present wallpaper.

`Emerald` keeps the icons, always-on display and lock screen layout of `Glory`.

## Wallpaper editor: centred and without blocks

Honor's wallpaper editor asks an AI which section of a picture to show. It does so even when the picture has exactly the
shape of the screen: the green orbs came out enlarged by 1/0.85 and up to 180 pixels off centre. `build_editor.py` adds
one rule to `HnWallpaperEditor.apk` 153.0.0.637: a picture whose shape is within 1 % of the target is shown whole. Other
pictures still go through the AI, and moving or enlarging by hand works as before.

The editor also stores every wallpaper as JPEG with quality 90. That breaks slow dark gradients into visible 8x8 blocks.
The patch stores them with quality 98. The green picture itself needs a little grain for the same reason: a perfectly
clean gradient turns into blocks even at a high quality.

```bash
python3 build_editor.py STOCK_HnWallpaperEditor.apk HnWallpaperEditor.apk
```

Replace `system/priv-app/HnWallpaperEditor/HnWallpaperEditor.apk` and delete its `oat` folder and `.apk.prof`. The file
keeps Honor's signing block. Android accepts that for apps on the system partition only; it cannot be installed as an update.

## Themed icons for every app

With themed icons on, MagicOS draws its own apps in the wallpaper's colours. Other apps got their normal icon on a light
plate. `build_icons.py` changes `framework-magic.jar` so that these icons are redrawn in the same palette. There is no
list of apps and no drawing per app.

- An app with a monochrome layer gets that layer in the palette's strong colour on the plate.
- An icon that is a filled tile keeps its layout. Its usual edge colour becomes the plate, and everything that differs
  from it becomes a mark. The scale follows the clearest 3 % of the icon, so a faint mark stays visible.
- A free-standing logo is drawn smaller on the plate in the same way.
- An icon with nothing to show keeps Honor's result. No icon can become blank.
- Dark mode needs no extra code, because the colours come from the active palette.
- The hourglass of Kids mode had a darker plate than all other icons. One colour in `CubeRes.hnp` was wrong; the script
  corrects it.

```bash
python3 build_icons.py STOCK_framework-magic.jar STOCK_CubeRes.hnp out
```

Replace `system/framework/framework-magic.jar` and `system/magic/china/themes/CubeRes.hnp`. The jar is part of the boot
class path: compile the boot image (`system/framework/arm64/boot*`) again with `dex2oat` on the phone, against exactly this
jar. `icons/test/IconSheet.java` draws the icons of all installed apps on one sheet, without changing the system.

Seen on the home screen in light and dark mode with Vulkan Caps Viewer, Remote Assistant and BakaSU.

## Icon styles in the wallpaper's colours

Three styles draw every icon in the wallpaper's Material You palette:

| Style | Symbols | Plate | Changes with light and dark mode | Changes with the wallpaper |
|---|---|---|---|---|
| `Glory (dynamic)` | dark in light mode, light in dark mode | solid | yes | yes |
| `Transparent Light` | light | glass with a dark tint | no | yes |
| `Transparent Dark` | dark | glass with a light tint | no | yes |

The two glass styles use Honor's own glass, so `Transparency mode` (liquid or frosted) works with them. Honor's
`Transparent Icon`, `Colorful Transparent Icon` and all other styles stay as they are.

- `DadaPalette` reads the palette of the night or the day resources, whatever mode the phone is in. `DadaGlass` finds out
  which style is in use: `transparent_config.xml` of the two styles has the extra entries `dynamic` and `light`.
- The tint keeps symbols readable on wallpapers that have both bright and black parts: 32 % of the plate's colour for
  `Transparent Light`, 45 % for `Transparent Dark`.
- Both places where you choose a style show live icons in the present palette, also while another style is in use:
  `Settings > Home screen & style > Icons`, and on the home screen pinch > `Wallpaper & style` > `Icons`.
- Choosing one of the three styles turns themed icons on, another style turns them off.
- The Calendar icon always shows its weekday and date. Before, they could be drawn in the colour of the plate.

```bash
python3 build_icon_styles.py STOCK_aa_transparency.hwt out
python3 build_settings.py STOCK_HnThemeSetting.apk out/HnThemeSetting.apk
python3 build_editor.py STOCK_HnWallpaperEditor.apk out/HnWallpaperEditor.apk
python3 build_launcher.py STOCK_HnLauncher6.apk out/HnLauncher6.apk
```

Copy both `.hwt` files to `/product_h/region_comm/china/themes/`. They are made from the style file of your own phone and
are not included here. The framework part comes from `build_icons.py`.

Run `verify_app.sh` on the phone for each rebuilt app before you put it into an image. It asks Android's own verifier to
check every class. An error it finds here would otherwise close the app the first time that page is opened.

## Monet coloring system & MD3e system apps (`Settings > Home screen & style > Colors`)

Honor hides Android's Material You (`Monet`) palette picker on MagicOS 11. `colors_rs/` and `monet_md3e/` add a full
`Colors` page directly inside `Settings > Home screen & style`:

- **Native Rust `SPEC_2026` Monet engine (`colors_rs/` -> `/system/lib64/libdada_colors.so`):** extracts wallpaper seed
  colors in HCT/CAM16 and builds 11 palettes (wallpaper-derived schemes + Monochrome #11) with 16 KiB ELF alignment and
  minimal `DT_NEEDED` (`libc`, `libdl`, `liblog`, `libm`).
- **Live `Colors` picker (`monet_md3e/settings/`):** live side-by-side Wallpaper/Icon and Settings preview cards,
  `Apply to system apps (BETA)` toggle (`Settings.Secure.dada_colors_system_apps`), authentic native MagicOS
  `HnTransparencyRadioGroup` frosted glass pill when OFF, and Material Design 3 Expressive (`MD3e`) Connected Button
  Group (`Colors | Settings`) when ON.
- **Palette tiles (`ColorsView.SwatchView`):** each palette is a 4:3 tile with its three main colours as overlapping
  circles, the first one in front. A 5 px border shows the selection: quiet gray for the others, blue for the chosen one,
  or the palette's accent while `Apply to system apps (BETA)` is on. The palettes themselves are unchanged.
- **Zero-delay MD3e Settings & `Home screen & style` theming (`SystemPalette`, `Md3eControls`, `Md3eIcons`,
  `EditorPalette`, `EditorMd3eControls`, `EditorMd3eIcons`):**
  - Synchronous `RecyclerView$Adapter` bind-time styling with zero scroll lag and zero per-frame allocations.
  - Segmented tonal cards (`HnCardDrawable`), MD3e switches (`HwSwitch`), sliders (`HwSeekBar`), circular icon badges
    (including `WLAN` and `Honor AI & YOYO` AI sparkle badge), and connected button groups (`Sound | Haptics` with
    section-surface unselected pill, horizontal drag-follow, and damped spring bounce-back).
  - Preserves `HnGradientBlurTopContainer` `extraHeight` bottom inset (zero top-card clipping across all sub-pages) and
    suppresses Honor's white scroll blur scrim (`HnBlurController`) when MD3e is ON so headers match the active Monet
    canvas seamlessly in Light, Dark, and Monochrome #11.
- **Static Monet icon overlays (`monet_md3e/build_icon_overlays.py`):** generates `MagicOSDadaIconColors.apk`
  (`androidhnext`) and `MagicOSDadaLauncherColors.apk` (`com.hihonor.android.launcher`) mapping two-tone icon plates and
  calendar dates directly to `@android:color/system_accent*` (700 on 100 by day, 200 on `accent2_800` by night).

```bash
export ANDROID_NDK=/path/to/android-ndk
./colors_rs/build_colors_rs.sh out/libdada_colors.so
python3 monet_md3e/build_icon_overlays.py out
```

## Lock screen fingerprint background & Full-Screen AoD (`fp_background/`)

Adds a `LOCK SCREEN FINGERPRINT BACKGROUND` section inside `Settings > Home screen & style > More customization`
(`FpBackground.java`, `GlassCircle.java`) paired with `SystemUI` rendering (`FpGlass.java`):

- 5 selectable circle sizes rendered using Honor's native QS glass blur (`125%` scale), spring touch bounce, and
  `69 px` dynamic spacing above lock-screen shortcuts.
- Clean 4/4 sleep-state behavior: circle stays hidden on standard fingerprint-only and black-clock AoD while remaining
  aligned on Lock Screen and Full-Screen AoD.
- `fp_background/patch_fullscreen_aod.py` fixes Full-Screen AoD tinting on `KeyguardFingerPrintView` so the fingerprint
  glyph stays pure white (`-1`) instead of picking up wallpaper tint.

## Lock screen 4-size glass clock & Magic Desktop Border (`clock/`, `desktop_border/`)

- `clock/`: 4 selectable glass clock sizes across `SystemUI` and `HnLauncher6`. When the phone unlocks, the lock screen's
  clock turns into the home screen's clock in one movement:
  - `KeepClock.java` (SystemUI) keeps the digits solid while everything around them fades with the finger. The lock
    screen's window stays until the launcher has drawn the same digits at the same place, 350 ms at most.
  - `ClockMorph.java`, `Handover.java` and `TallClock.java` (launcher) start from those digits and move them to the home
    clock's size and place.
  - `LockClock.java` measures the digits as they are really drawn, and `TallDigits.java` starts with that same weight.
    Each picture is measured once per font and size.
  - The glass material scales its edge, lens and light by the view's bounds, so the bounds only grow during the movement.
    Smaller bounds at the end would light the digits anew.
  - Both sides only send each other a notification at an unlock. There is no polling and no service.
  - Calls to add: `KeepClock.alpha`, `scale` and `visibility` at the start of `HwKeyguardBottomArea.setAnimaAlpha` and
    `setAnimaScale` and of `NotificationShadeWindowView.setVisibility`; `KeepClock.going` at the start of
    `HwStatusBarKeyguardViewManager.startPreHideAnimation` and `hide`; `ClockMorph.leaving` in
    `CircularUnlockAnimationManager.onPause`; `ClockMorph.waitTime` in place of the 50 ms in
    `UnlockLauncherAnimationRunner.onCreateAnimation`.
  - The clock and the icons are one animation that holds until the lock screen's window is gone, so both start on the same
    frame.
  - With a PIN the lock screen's digits fade as before and the home clock fades in softly.
  - `stubs/` holds signatures only, to compile against.
- `desktop_border/`: `BorderButton.java` adds the `Magic Desktop Border` toggle inside `HnPCSystemUI.apk`.

## Install into a ROM image

1. Replace `system/priv-app/HnThemeManager/HnThemeManager.apk`. Delete its `oat` folder and `.apk.prof`; both describe
   the old code.
2. Copy `assets/offline_index.tsv`, `picks/` and `thumbs/` into `/product_h/etc/wallpaper/`, next to the folders that are
   already there. Copy `wallpaper1.jpg` to `/product_h/wallpaper/`.
3. Your key is not Honor's, so the app would lose its signature permissions. `framework/DadaSignerTrust.java` shows how
   the port keeps them: only for three listed preinstalled apps, only with the port's own key, never after an update.
   It needs a call in the permission check of `services.jar`.

This cannot be installed as a normal app update.

## Tested on

Xiaomi 15 (`dada`) with a MagicOS 11.0.0.125 port: online, offline, after `pm clear`, and applying to each screen.

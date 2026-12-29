# Levinium Photos: notes for Claude

The README covers features, build commands and the code layout. These are the rules and
facts that a new session on any computer needs on top of it.

## Rules

- **FOSS only, no Google Play Services.** No ML Kit, Firebase, Play Billing or other `com.google.android.gms`
  dependency. Phase 2 AI features must use open models that run on the device.
- **No network permission.** Do not add `INTERNET` to the manifest.
- **Build conventions match Levinium Messages** (the user's Fossify Messages fork): Kotlin
  2.4.10, AGP 9.3.1, compile/target SDK 36, min SDK 26, Java 17, version catalog, `APPLICATION_ID`
  and `LEVINIUM_VERSION_*` in `gradle.properties`, detekt with the shared `detekt.yml`.
- **Compose BOM is pinned at 2026.06.01.** Later BOMs (2026.08.00 on) pull Compose 1.12+, whose
  AARs require compileSdk 37. Raise compileSdk before raising the BOM.
- **Detekt baseline** (`app/detekt-baseline.xml`) holds the issues of the MVP, mostly MagicNumber.
  New code should not add to it.
- **Commits** are authored as the repo-local `levinium` identity. No AI co-author trailer.
- **Colour work is one `AdjustOp`**, applied before annotations. Keep its maths in `ColorMath`
  (no Android types) so `ColorMathTest` can cover it.
- **Session file format is on disk.** Op types are written under the fixed names in `OpNames`
  (`model/Session.kt`). Never rename those; for an incompatible change, raise `Session.VERSION`
  (old files are then ignored, not misread).
- **Time renders on the `profile` build** (`assembleProfile`), never the debug build, which is
  about 100 times slower at pixel loops. Both log `LeviniumRender` lines. `profile` is the
  R8-shrunk release build signed with the debug key: run it before a release to catch
  shrinking breaking JNI (Tesseract, ONNX Runtime) or serialization.
- **Auto-hide uses `RegionMode.BOX`**, never pixelate or blur: those can be partly reversed
  (Depix and similar). Pixelate averages each block; it must never go back to sampling.
- **Hidden text is covered past its box** (`model/TextCover.kt`, unit tested): Tesseract's box can
  start inside the first letter, and 0.1.0 left the edge of a card's first digit showing.
- **Tesseract comes from JitPack**, limited in `settings.gradle.kts` to its one group. Nothing
  else may come from JitPack. The English model is `assets/tessdata/eng.traineddata` from
  tessdata_fast, stored uncompressed (`noCompress`) and copied to `no_backup/ocr` on first use.
- **Find text scans the image as captured**, not as the user rotated it, and tries other
  quarter turns only when unsure (`SURE_CONFIDENCE`, `SURE_SCORE` in `EditorViewModel.kt`,
  tuned on the phone: upright text scored ~198 at 94% mean confidence, sideways 0 to 29).
- **Faces use YuNet** (`assets/models/face_detection_yunet_2023mar.onnx`, MIT, licence beside it)
  on ONNX Runtime `onnxruntime-android` from Maven Central, held at 1.22.0: 1.32 doubles the AAR
  (59 MB) for nothing YuNet needs. Native libraries are compressed (`useLegacyPackaging`), which
  took the debug APK from 98 MB to 56 MB. `MIN_SCORE` (0.7, `detect/FaceDetector.kt`) was tuned on
  a public-domain NASA group photo: faces 0.93 to 0.95, wall panels 0.30 to 0.67. Faces default to
  blur, the one place blur is the default: a face is not text to be guessed back.
- **Erase uses MI-GAN** (`assets/models/migan_pipeline_v2.onnx`, the authors' whole ONNX pipeline:
  uint8 RGB image and mask in, any size; MIT, licence beside it). `EraseOp` keeps only the
  filled stroke as a base64 PNG in source pixels before straightening, so nothing re-runs the
  model. The stroke is grown by `GROW` (1.25) because a stroke ending on an object's edge left
  its rim, which the model then spread into the hole. A context of half the hole size was tried:
  no sharper, and it drew a row of dark dots.
- **R8 needs `-keep class ai.onnxruntime.**`** (`proguard-rules.pro`): ONNX Runtime's JNI finds
  classes by name and the AAR has no rules; without it the shrunk app aborts in
  `OrtSession.run`. The `profile` build type must stay declared after `release`: `initWith`
  copies only what release has set so far, and declared first it was never shrunk.
- **Erase caps the hole at `MAX_HOLE` (256 px) in the model's input** (`model/EraseMath.kt`). A
  Large stroke touching a horizon, 384 px across in the input, came back with an orange shape
  invented in it, on the emulator and in Python ONNX Runtime alike; 320 and 256 were clean.
- **APKs are split per ABI** (`splits.abi` in `app/build.gradle.kts`) plus a universal one. Version
  code = `LEVINIUM_VERSION_CODE` x 10 + 0 universal, 1 armeabi-v7a, 2 arm64-v8a, 3 x86_64; never
  change that scheme, codes must only grow. `-Pabi=<abi>` builds one (F-Droid's recipe uses it,
  `docs/fdroid/`). `./gradlew releaseApks` copies release APKs, named for GitHub, to
  `<build dir>/dist`. 32-bit x86 libraries are excluded from packaging.
- **The About screen lists every bundled third-party part** (`ui/About.kt`, licence texts in
  `assets/licenses` and `assets/models`). Add a dependency there when you add one to the build.
- **Releases match Levinium Messages:** GitHub releases on `levinium/LeviniumPhotos` only,
  tag `v<version>`, notes in `docs/release-notes/<version>.md`, F-Droid text and pictures in
  `fastlane/metadata/android/en-US` (changelog per version code), README screenshots in
  `docs/screenshots`. Screenshots are taken in dark mode (`cmd uimode night yes`) and use synthetic images only (no real faces, no real data).
- **The icon** is a crop frame around the "Le" of Levinium Messages' icon (same letters and line weight),
  near-black `#0E0F12` with one amber `#FFC857` half. `graphics/icon.svg` is the master for the PNGs.
- **Straighten turns the photo, not the frame.** `StraightenOp` acts on source pixels first
  (`Geometry.imageMatrix`) and zooms to cover; draw-op coordinates are straightened source
  pixels, so `EditorViewModel.straightenedOps` maps them (`DrawOp.mapped`) whenever the angle
  changes. Region areas become their turned bounds: they may grow, never shrink. The crop is
  not mapped.
- **Back closes the innermost thing first.** A photo opens on `Tool.NONE`. Back first drops a
  picked mark, then (as tapping the open tool does) returns to `NONE`; Back on `NONE` closes the photo, asking Save copy /
  Overwrite original / Discard edits / Cancel when `isDirty`. Closing returns to the viewer or gallery it was opened from, or ends the activity when another app
  sent the photo (`EditorActivity.broughtImage`). Keep `NONE` handled in every `when (vm.tool)`.
- **Every open tool has Cancel and Apply** (`ui/ToolHeader.kt`). Open and close tools only through
  `EditorViewModel.openTool`, which marks the tool's start in `History` (`beginTool`). Apply, Back,
  tapping the open tool and switching tools all keep its changes; `cancelTool` goes back to the
  start and leaves the steps ahead for Redo. The start is kept in the session file (`toolStart`).
- **The gallery reads MediaStore** with `READ_MEDIA_IMAGES` (plus `READ_MEDIA_VISUAL_USER_SELECTED`
  on 14+, `READ_EXTERNAL_STORAGE` up to 32). It is optional: the system photo picker and
  `OpenDocument` stay as ways in that need no permission. No image-loading library: thumbnails
  come from `ContentResolver.loadThumbnail` with an `LruCache`. Photos only, no videos.
- **The app was Levinium Photo Editor (`com.levinium.photoeditor`) up to 0.1.1.** The local folder may
  still have the old name. Leave the old release notes and changelogs as they are.
- **Deleting goes through `PhotoRemover`.** The app always asks first in `RemoveDialog`, with a button naming
  the action (Move to trash / Delete permanently); restoring asks nothing of its own. Android 11+ then
  shows its own `createTrashRequest` / `createDeleteRequest` dialog, whose button says Allow and cannot be
  renamed, unless the user turned on Media management (`MANAGE_MEDIA`, Android 12+), which the dialog
  links to. Android 8 to 10 have no trash: deleting is final and goes one by one (Android 10 asks per
  photo another app made, via `RecoverableSecurityException`).
- **Buttons name their action** ("Add text", "Discard edits", "Overwrite original"), never OK, Done, Yes,
  Allow or Confirm. Sentence case.
- **A speech bubble is a `TextOp` with a `tail`** (the point it reaches to), drawn as a rounded box
  joined to a point (`Renderer.bubblePath`, after Snipium's `CalloutAnnotation`). New bubbles are white
  with a soft shadow, no outline, and text in the colour (black by default, `ToolStyle`); Outline,
  Shadow and Filled are chips. `outline` defaults true and `shadow` false in `TextOp` so bubbles saved
  by 0.2.4 still draw as they did. New bubbles are placed beside the tapped
  spot by `placeBubble`, flipped to stay inside the image.
- **Bubble kinds are `BubbleKind` on `TextOp`** (stored by name; old bubbles read as `SPEECH`).
  Shapes other than speech are in `render/BubbleShapes.kt`. Captions and sounds keep a `tail` but
  draw no point: use `TextOp.pointer`, never `tail`, for anything drawn or grabbed. A sound's
  letters are `SOUND_SCALE` times the text size (`Renderer.lettering`). The kind buttons
  (`ui/BubbleOptions.kt`) are drawn by `Renderer.drawOp`, so a change to a shape shows there too.
- **The comic crop box uses `CropMath.hit`/`drag`** like the editor's crop, in fractions of the
  photo, and its touch area includes the `MARGIN` round the photo so edges on the border can be
  taken from outside.
- **Every markup tool picks marks up; there is no Select tool** (`ui/Selection.kt`, maths in
  `model/Turn.kt`, unit tested). A tap on a mark picks it; its options replace the tool's. Text,
  bubble and step tools place only when nothing is picked, so the first tap away drops the pick.
  Handles stand `FRAME_PAD` off the mark, and a touch inside the mark moves it before any corner
  takes it. Turning and scaling go through `Shapes.turned`: text and steps scale `size`/`radius`
  and turn `lin`; shapes keep an `angle` (and turn with Straighten); blur areas never turn; a
  bubble's `tail` stays put. A second finger on a picked mark pinches and twists it
  (`pinchSelection`), which the emulator cannot test.
- **Text is typed in place** (`ui/TextEntry.kt`): a tap with Text or Bubble, or editing a picked
  one, opens a bar above the keyboard in place of the tools, and the mark is drawn on the photo
  as live ops (a new one under `PREVIEW_ID`, with a `|` where the cursor is) until Add/Done, a
  tap on the photo or Back keeps it, or Cancel drops it. There is no text dialog.
- **Option buttons are tiles** (`ui/ActionTile.kt`): an icon over a short label, 56 dp high.
  `ActionTile` acts, `ToggleTile` is on or off, `ChoiceTile` is one of a set. Use them, not
  text-only chips or wide buttons, for anything in the tool options.
- **Text's Auto colour** (`ToolStyle.textAuto`, `render/Legible.kt`, unit tested) samples the
  photo under the text and judges black and white by WCAG contrast against the least kind 10% of
  it; below 4.5:1 it also sets `TextOp.outlineLetters`. Picking a palette colour turns Auto off.
  `outlineLetters` is a field of its own because `outline` was stored as true on old plain text.
- **The full colour picker** (`ui/ColorPicker.kt`, after Snipium's `ColorChooser`) takes the
  tool options' place, so the photo stays in view, and recolours a picked mark live with
  `setLive`, committing once on Use colour (one undo step). It works in HSB (`model/Hsv.kt`, unit
  tested) so the hue survives grey and black. The eyedropper reads `Rendered.bitmap`, the photo
  as shown with its markup. Its state is `ColorPickerState`, outside `EditorViewModel`, which is
  at detekt's LargeClass limit. There is no opacity: marks are opaque.
- **Comics** (`ComicViewModel`, `ui/Comic*.kt`): the layout maths is `model/Comic.kt` (unit tested).
  Rows are justified: each row spans the page and its height makes its panels, at their own shapes,
  fill it. Auto tries every arrangement and keeps the page nearest 4:5 (Big first only when clearly
  better). A photo's custom crop (`PhotoFrame.crop`, fractions) stands in for the whole photo: its
  shape sets the panel's and zoom/pan act inside it. One gesture per panel (`panelGestures`): a tap
  picks, one finger pans, two pinch. Previews are 800 px copies; `ComicRender.export` reads each
  photo again at twice its panel size, one at a time, and the page is capped at 4096 px.
- **Viewer gestures share with the pager** (`ui/ZoomImage.kt`): one finger is left unconsumed when the
  photo is not zoomed or is at its edge, so the pager can turn the page. Zoom maths is `model/Zoom.kt`.
- **After Save copy, the viewer shows the copy, not the original** (`GalleryViewModel.viewCopy`). Going
  back to the original put its Share button one tap from sending what had just been hidden.
- **Save never overwrites.** The Save button saves a copy; overwriting is only behind its arrow (`ui/SaveButton.kt`)
  or the closing dialog, always through `OverwriteDialog`. `io/Originals.kt` checks write access first, makes the
  whole new file in the cache, then writes it, putting the original back on failure. Only JPEG and PNG
  (`model/Overwrite.kt`). Afterwards the written photo becomes the new base with an empty history and the
  session is rewritten: old steps on the new file would be applied twice after a restart.
- **Undo names its step** from the before/after op lists (`model/EditSteps.kt`, unit tested), so
  a new op type needs a name there. Multi-op actions (Hide found, Hide faces) must stay one
  `commit` so they undo as one step.
- **Test screenshots stay out of git.** `test-shots/` is gitignored because device screenshots
  show personal data (calendar, notifications).

## Crop requirement (the reason this app exists)

The user's previous editors failed at the bottom edge of full-screen screenshots, because the
image filled the view to its edge. Keep `IMAGE_MARGIN` (32 dp) and `TOUCH_SLOP` (36 dp) in
`ui/EditorCanvas.kt`, and keep `CropMath.hit` taking the edge for touches that start outside the
frame. `CropMathTest` covers on-edge, just above, just below and far below.

## Building inside OneDrive

This checkout lives in OneDrive on the main computer. OneDrive offloads and locks files in
`build/`, which breaks Gradle, so `local.properties` there sets `build.root` to a `.build` folder in
the user's home folder, and APKs land in `<build.root>/LeviniumPhotos/app/outputs/apk/`.
Check `local.properties` for the line; without it, APKs are in `app/build/outputs/apk/` as usual.

## Testing

Prefer the emulators: AVD `lpe36` (Android 16, plain image, no Google services, 1080 x 2400,
status bar 63 px, nav bar 126 px) for screenshots and release checks, and `lpe26` (Android 8.0) for
the oldest supported version. Install the `x86_64` APK on them. Start one with
`emulator -avd lpe36 -no-snapshot-save -no-boot-anim -no-audio` (run it in the background) and
wait for `getprop sys.boot_completed` to read 1. With both running, pass `-s emulator-5554` or
`-s emulator-5556` to adb. The emulator erases in about 2 s and reads text in about 1 s.

Real phone, when one is plugged in: Pixel 10 Pro XL on GrapheneOS, 1080 x 2404, 3-button
navigation, over adb. Ask before using it.

```sh
adb install -r <build dir>/outputs/apk/debug/levinium-photos-*-debug.apk
# open an image from MediaStore by id, as the screenshot Edit button does
adb shell am start -a android.intent.action.EDIT -d content://media/external/images/media/<id> \
  -t image/png --grant-read-uri-permission -n com.levinium.photos.debug/com.levinium.photos.EditorActivity
adb shell input swipe 700 1885 700 1600 500   # drag starting just below the bottom edge
```

Wait for the editor to be the resumed activity (`dumpsys activity activities | grep topResumed`)
before sending taps, or they land on the launcher or the notification shade.

For large-photo tests, generate a synthetic image on the PC and push it to
`/sdcard/Pictures/LeviniumTest/` (then a `MEDIA_SCANNER_SCAN_FILE` broadcast gives it an id).
Never open the user's own photos. Delete the test image and its saved copy afterwards.
`adb shell input` has no multi-touch, so pinch zoom can only be tried by hand.
For Find text, generate a screenshot-sized PNG with made-up personal data (example.com,
555 numbers, the 4111 1111 1111 1111 test card), never a real screenshot.

To test process death: edit, press Home, `adb shell am kill com.levinium.photos.debug`, then
reopen it from Recents (`input keyevent KEYCODE_APP_SWITCH`, tap the card). Session files are in
`adb shell run-as com.levinium.photos.debug ls no_backup/sessions`.

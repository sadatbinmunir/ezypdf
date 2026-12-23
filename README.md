# EZYpdfeasypdf

Personal offline utility tool for reading, scanning, annotating, editing, organizing, converting, securing, and OCR-indexing PDF documents on Android — 100% on-device, watermark-free, and with zero network permissions.

---

## Privacy & Offline Design

- **No network access:** `android.permission.INTERNET` and `com.google.android.gms.permission.AD_ID` are explicitly stripped via `tools:node="remove"` in `AndroidManifest.xml`, so even transitive libraries cannot add them.
- **No tracking or ads:** Zero analytics, cloud, or ad SDKs are included. Monetization hooks (`AdManager` / `NoOpAdManager` / `EntitlementManager` / `AdCooldownTracker`) are wired locally behind `BuildConfig.ADS_ENABLED = false` and render `0.dp` with no network activity.
- **Zero watermarks:** Every scan, edit, merge, split, compression, and conversion exports clean PDFs unless you explicitly apply your own watermark or stamp.

---

## How the Project Works

### 1. Architecture
**Kotlin + Jetpack Compose + Material 3**, targeting **Android 16 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 28`)**, structured around:

```text
Compose UI (stateless screens, Material 3, edge-to-edge WindowInsets)
   │  observes StateFlow<UiState>, emits user actions
   ▼
ViewModels (Lifecycle ViewModel + AppContainer factory)
   │  dispatches heavy work on Dispatchers.IO / Default
   ▼
On-Device Engines
   ├── core/pdf/      → PdfRendererHelper, PdfBitmapCache (LRU), Text/TOC/Search,
   │                    AcroForm helper, TTS controller, Organizer, Merge/Split,
   │                    Multi-tier Compression, Converters, Watermarks, AES-256 Security
   ├── core/scanner/  → ScanGeometry, ScanImageProcessor (filters, 4-point warp,
   │                    Book Spread split, ID Card A4 layout, PDF export)
   ├── core/editor/   → Normalized annotation models, Undo/Redo stack,
   │                    SignatureProcessor (draw/type/scan background removal),
   │                    PdfFlattenEngine
   ├── core/ocr/      → MlKitOcrEngine (bundled Latin model), SearchablePdfBuilder
   └── core/security/ → AppLockController (timeout policy) + biometric-compose gate
   ▼
Local Data Layer
   ├── Room DB        → Documents, Folders, Tags, Bookmarks, Signatures,
   │                    Annotations, and OCR text indexed with FTS4
   ├── DataStore      → Theme, viewer defaults, compression tier, app lock, cooldown state
   └── File Storage   → App-managed documents/, exports/, signatures/, SAF import,
                        FileProvider sharing, Android PrintManager
```

Dependency wiring uses a single manual **`AppContainer`** (`core/di/AppContainer.kt`) instead of Hilt, keeping builds fast and dependencies transparent.

### 2. Core Workflows

- **Home & Library (`feature/home/`):**
  - Tabs for **All**, **Recent**, **Favorites**, and **Folders**, with sorting and grid/list toggle persisted in DataStore.
  - Search queries both filenames and indexed OCR text via SQLite **FTS4** (`ocr_page_text_fts`).
  - Registers `ACTION_VIEW` (`application/pdf`) and `ACTION_SEND` / `ACTION_SEND_MULTIPLE` (`application/pdf`, `image/*`) so PDFs and images can be opened or shared straight into the app.
- **PDF Reader (`feature/reader/`):**
  - Memory-bounded `LruCache<PdfPageKey, Bitmap>` paired with a `Mutex`-guarded `PdfRenderer` wrapper prevents OOM crashes on large files.
  - Supports **Vertical**, **Single-Page Swipe**, **Horizontal**, and **Reflow / Text-Only** modes, plus **Original / Night / Sepia** `ColorMatrix` rendering, reader brightness override, and keep-screen-on.
  - Includes pinch/double-tap zoom, interactive page scrubber, thumbnails grid, clickable PDF outline/TOC, Room-backed bookmarks, full-text search with snippets, offline **Text-to-Speech**, auto-resume, and interactive **AcroForm** field editing via PdfBox.
- **Camera Scanner & Image-to-PDF (`feature/scanner/`):**
  - Prefers **ML Kit Document Scanner (`SCANNER_MODE_FULL`)** and automatically falls back to an offline **CameraX + manual draggable 4-corner perspective crop** (`Matrix.setPolyToPoly`) when Play Services or cached modules are unavailable.
  - **Review & Enhancement Studio** provides Original / Magic Color / B&W / Grayscale filters, brightness/contrast sliders, 90° rotation, reordering, **ID Card A4 front+back compositing**, **Book Spread center-splitting**, and watermark-free export (A4 / Letter / Fit-to-Image + margins).
- **Annotations, E-Signatures & Content Editing (`feature/editor/`):**
  - Stores annotations in Room using normalized `[0..1]` page coordinates until flattened so edits survive restarts across zoom levels and rotations.
  - Supports Highlight, Underline, Strikethrough, Ink Pen/Marker, Shapes (rectangle, circle, line, arrow), Sticky Notes, Text Boxes, Whiteout + auto-sampled background cover with replacement text, Image insertion, Eraser, and Undo/Redo.
  - **Signature Studio** creates reusable transparent PNG signatures via **Draw** (smooth Bezier canvas), **Type** (script/serif/cursive styles), or **Scan** (automatic white-paper background removal).
  - **Flatten PDF** permanently bakes edits into page content streams via PdfBox.
- **Utility Toolkit (`feature/tools/`):**
  - **Page Organizer:** reorder, rotate 90° L/R, duplicate, delete, insert blank page, crop margins, extract pages.
  - **Merge & Split:** multi-PDF combine and split by custom page ranges (`1-3, 5, 8-12`) or every N pages.
  - **Compress PDF:** Low / Medium / High embedded-image re-encoding with before/after size reporting.
  - **Convert Hub:** PDF → JPG/PNG (`MediaStore` `Pictures/EZYpdfeasypdf`), PDF → `.txt` / `.md`, and Text/Markdown → formatted PDF.
  - **Watermark, Stamps & Page Numbers:** text/image watermarks (opacity, angle, tiled/centered), quick/custom stamps, and automatic page numbering.
  - **Security:** AES-256 open/owner password encryption and PDF unlocking.
- **Offline OCR & App Lock (`core/ocr/`, `core/security/`, `feature/settings/`):**
  - Bundled **ML Kit Text Recognition (`16.0.1`)** runs completely offline to extract text, index pages in Room FTS4 for Library Search, and embed an invisible selectable text layer (`RenderingMode.NEITHER`) to create searchable PDFs.
  - **Biometric App Lock** (`androidx.biometric:biometric-compose:1.4.0`) supports fingerprint/face unlock with device PIN/pattern fallback and configurable timeout (`Immediate`, `1 min`, `5 min`).

---

## Project Structure

```text
app/
├── src/main/
│   ├── AndroidManifest.xml
│   ├── res/
│   └── java/com/perfectpdf/app/
│       ├── PerfectPdfApp.kt           # Calls PDFBoxResourceLoader.init() + initializes AppContainer
│       ├── MainActivity.kt            # Edge-to-edge host, biometric lock gate, incoming intents
│       ├── navigation/                # AppRoute & NavHost
│       ├── core/                      # common, data (Room/DataStore/files), di, monetization, ocr, pdf, scanner, security, ui
│       ├── feature/                   # home, reader, scanner, editor, tools, settings
│       └── phase3/                    # Empty extension hook interfaces (no backend/cloud code)
└── src/test/                          # JVM unit tests (range parser, cooldowns, formatters, geometry, OCR/editor math, compression, lock policy)
```

---

## Build & Verify Locally

Requirements: **JDK 17+ (tested with JDK 21)** and **Android SDK 36** configured in `local.properties`.

```bash
# Build debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest

# Run Android lint
./gradlew lintDebug
```

On Windows PowerShell, use `.\gradlew.bat` in place of `./gradlew`.

*Note:* Debug builds include bundled offline ML Kit OCR native libraries across CPU architectures; use R8/ABI splits or an Android App Bundle (`.aab`) for smaller distribution builds.

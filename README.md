# Product image pipeline (Java)

When a user uploads a product photo, this service removes the background, makes it transparent and upscales
it, keeping the product's appearance and proportions. It returns a PNG with an alpha channel.

Everything runs in Java 17 on the CPU: ImageIO handles decoding and encoding, and ONNX Runtime Java runs the
pretrained segmentation model. There's no Python, no cloud API and no model training.

```
upload ─► validate (size, format, header dimensions) ─► decode (+EXIF rotation) ─► segment (ISNet, ONNX)
       ─► alpha matte at original resolution ─► clean edge colours (no halo) ─► upscale RGBA (Lanczos, premultiplied)
       ─► PNG ─► response          original bytes stored untouched in storage/originals, result in storage/processed
```

## Decisions in one paragraph

**Background removal** uses **ISNet general-use** (Apache-2.0, ONNX). On test scenes with exact ground truth it
matched RMBG-1.4 on plain backgrounds (IoU 0.997) and kept 1 px details that U2Net loses. **Upscaling** uses
**Lanczos-3 in premultiplied-alpha space**, not AI. Against ground truth, Real-ESRGAN scored lower on
fidelity (PSNR 1.5–5 dB worse). It also changed how the product looks: it invented texture and removed real
surface detail. And it was about 1,000–4,000× slower on a CPU (86 s compared with 0.08 s for a 1280 px photo at
2×). AI upscaling is still built in and tested as an opt-in mode (`pipeline.upscaleMethod=AI`).

---

## 1. Research findings

### Project inspection
The directory was empty, with no existing application, so this is a new minimal Maven project. Java 17 (Temurin
17.0.20) was installed. No build tool was installed, so a Maven wrapper (`mvnw`, Maven 3.9.9) is included.

### Background-removal models (checked from the files, not assumed)

The input and output shapes were read from each ONNX file with ONNX Runtime. Normalisation isn't stored in the
graph, so it comes from each model's reference preprocessing code.

| model | licence | file size | input | normalisation | output used |
|---|---|---|---|---|---|
| **ISNet general-use** ([DIS](https://github.com/xuebinqin/DIS)) | Apache-2.0 | 179 MB | `input_image [1,3,1024,1024]` fixed | x/255, mean 0.5, std 1.0 | 1st of 13 outputs `[1,1,1024,1024]`, sigmoid, min-max normalised |
| U2Net ([U-2-Net](https://github.com/xuebinqin/U-2-Net)) | Apache-2.0 | 176 MB | `input.1 [1,3,320,320]` fixed | x/255, ImageNet mean/std | 1st of 7 outputs `[1,1,320,320]` |
| U2NetP | Apache-2.0 | 4.6 MB | `[1,3,320,320]` fixed | as U2Net | as U2Net |
| [RMBG-1.4](https://huggingface.co/briaai/RMBG-1.4) | **BRIA licence: non-commercial**; commercial use needs an agreement | 176 MB | `input [N,3,1024,1024]` | x/255, mean 0.5, std 1.0 | `output` (dynamic dims) |

The ISNet and U2Net ONNX exports are the ones published by [rembg](https://github.com/danielgatis/rembg) (MIT).
RMBG-2.0 and BiRefNet were not chosen. RMBG-2.0 is non-commercial and BiRefNet is about 1 GB, which is heavy for
CPU inference. Neither was needed after the results below.

### Super-resolution model
[Real-ESRGAN](https://github.com/xinntao/Real-ESRGAN) x2plus and x4plus (BSD-3-Clause), exported to ONNX by
[SceneWorks/real-esrgan-onnx](https://huggingface.co/SceneWorks/real-esrgan-onnx). The SHA-256 checksums were
verified against that repo's published values. Input is `input [1,3,h,w]` float RGB in [0,1] with **dynamic**
h/w. Output is `[1,3,kh,kw]`. The model has no alpha channel, so RGB goes through the network and alpha is
upscaled separately with Lanczos, then the two are recombined.

---

## 2. Evaluation results

All numbers come from this machine: 12-thread CPU, no GPU, ONNX Runtime 1.20.0 CPU. To reproduce them:
`./mvnw test -Dtest=PipelineEvaluation -Deval=true`. The raw reports are in [`docs/`](docs/).

### Background removal

Synthetic 1024×1024 scenes give an exact ground truth. Each scene is a shaded bottle with a label, a thin
string and a **1 px** antenna. "Fine detail" is the recall on the string and antenna.

| model | plain bg IoU | plain bg fine detail | cluttered bg IoU (2 scenes) | ms / image |
|---|---|---|---|---|
| **ISNET_GENERAL** | **0.997** | **0.994** | 0.687 / 0.888 | ~900 |
| U2NET | 0.962 | 0.000 | 0.963 / 0.839 | ~340 |
| U2NETP | 0.966 | 0.006 | 0.951 / 0.960 | ~180 |
| RMBG_1_4 | 0.998 | 0.988 | 0.518 / 0.518 | ~1100 |

![plain](docs/examples/models_synthetic_plain.png)
*Left to right: ISNet, U2Net, U2NetP, RMBG-1.4. Each pair is the input and the cut-out on dark blue.*

What the numbers mean in practice:
- **ISNet and RMBG preserve fine edges.** **U2Net produces smooth blobs:** on product photos it cuts off straps,
  cables and thin parts.
- The synthetic "cluttered" scenes are deliberately adversarial, with high-contrast shapes touching the
  product. ISNet and RMBG keep some of that clutter. U2Net gets a higher IoU there only because it outputs one
  compact blob.

  ![complex](docs/examples/models_synthetic_complex.png)
- On the **real** cluttered photos (a sneaker on floor tiles, a kitchen counter scene), ISNet, U2Net and RMBG
  performed similarly well. U2NetP lost part of the kettle.

**Edge colours (halo).** On soft edge pixels, the average RGB distance from the true product colour is
**151** if the original pixel colour is kept, and **72** after this pipeline's edge-colour estimation. The
estimate solves `I = aF + (1−a)B`, using background and foreground colours averaged over nearby confident
pixels.

| plain background | thin cable |
|---|---|
| ![](docs/examples/cutout_plain_perfume_bottle.png) | ![](docs/examples/cutout_fine_headphones_cable.png) |
| **cluttered: sneaker on tiles** | **cluttered: kitchen counter** |
| ![](docs/examples/cutout_complex_sneakers.png) | ![](docs/examples/cutout_complex_coffee.png) |

### Upscaling: traditional vs AI on the same inputs

Method: take a 512×512 crop of a real photo, downscale it, then upscale it back with each method and compare to
the original crop. PSNR is in dB (higher means closer to the truth). Sharpness is the mean gradient relative to
the original (1.0 = as sharp as the truth; above 1 means texture was invented).

| image | factor | bicubic PSNR / sharp. | Lanczos PSNR / sharp. | Real-ESRGAN PSNR / sharp. |
|---|---|---|---|---|
| perfume bottle | x2 | 29.78 / 0.44 | **29.99** / 0.48 | 27.54 / 0.50 |
| perfume bottle | x4 | 27.14 / 0.23 | **27.25** / 0.25 | 25.80 / 0.41 |
| headphones | x2 | 35.78 / 0.39 | **36.01** / 0.44 | 34.33 / 0.51 |
| headphones | x4 | 33.49 / 0.22 | 33.58 / 0.24 | **33.61** / 0.27 |
| sneaker | x2 | 35.66 / 0.85 | **36.15** / 0.89 | 31.36 / 1.01 |
| sneaker | x4 | 31.01 / 0.68 | **31.32** / 0.72 | 26.55 / 1.16 |

![x4](docs/examples/upscale_x4_plain_perfume_bottle.png)
![x4](docs/examples/upscale_x4_complex_sneakers.png)
*x4, left to right: bicubic, Lanczos, Real-ESRGAN, original.*

Real-ESRGAN looks crisper, but it **changes the product**. It smooths away real cracks and speckle on the
bottle and replaces the sneaker's knit texture with invented stitching. That conflicts with "preserve the
product's original appearance". Lanczos stays faithful and is a little sharper than bicubic at the same cost.

| cost (CPU) | bicubic | Lanczos | Real-ESRGAN |
|---|---|---|---|
| 640×758 cut-out, x2 | 31 ms | 11 ms | 40 s |
| 640×758 cut-out, x4 | 26 ms | 25 ms | 114 s |
| full pipeline, 1280×1516 photo, x2 | — | 2.6 s wall | 89 s wall |
| Java integration | none | none | tiled ONNX inference + separate alpha path |

**Recommendation: Lanczos (default).** AI upscaling would only be worth revisiting with a GPU, and only if
visual crispness matters more than faithfulness for some product categories.

### Pipeline time and memory (end to end, `java -jar`, including JVM start and model load)

| input | upscale | output | peak RSS | wall time |
|---|---|---|---|---|
| 233×263 | Lanczos x4 | 932×1052 | 696 MB | 2.0 s |
| 1280×1516 | Lanczos x2 | 2560×3032 | 785 MB | 2.6 s |
| 1280×1516 | Lanczos x4 (capped to 2.94×) | 3764×4458 | 779 MB | 3.3 s |
| 4013×3783 (15 MP) | Lanczos x2 (capped to 1.05×) | 4219×3977 | 921 MB | 4.1 s |
| 233×263 | AI x4 | 932×1052 | 856 MB | 13.6 s |
| 1280×1516 | AI x2 | 2560×3032 | 717 MB | 88.9 s |

In a long-running server the model is loaded once, so each request costs about 1.0–1.9 s of segmentation plus
roughly 0.1–0.5 s of resampling and PNG encoding.

### Latency work (CPU)

These were measured on 8–17 MP photos with `scripts/load-test.mjs`. Timings on this laptop vary by about ±20%
between identical runs, so the key comparisons were repeated.

| change | effect |
|---|---|
| Multi-threaded `PngEncoder` instead of ImageIO | encode 1.76 s → 0.23 s (7.7×), PNG 25% smaller |
| Fewer full-size copies per request | peak memory −28% at 2 parallel uploads |
| Edge-colour step on all cores, sliding-window blur | 250 ms → 99 ms on a 14.5 MP photo |
| Upload page sends 2 photos at a time (matches the server's 2 workers) | batch throughput +30–42% (3 runs) |
| Tried: splitting AI threads between parallel requests | rejected: single requests got 15% slower, no gain in parallel |

Result: about 2.9 s → 1.8–2.5 s per high-res photo, and about 24 → 35 photos/min for bulk uploads. What remains
is mostly ISNet inference (about 0.66 s) and JPEG decoding (about 0.4 s).

---

## 3. Setup

Requirements: JDK 17+, plus `curl` and `sha256sum` for the download script (Git Bash on Windows works).

```bash
sh scripts/download-models.sh          # ISNet only (required, ~179 MB)
sh scripts/download-models.sh --ai     # + Real-ESRGAN x2/x4, only needed for upscaleMethod=AI
sh scripts/download-models.sh --all    # + U2Net/U2NetP/RMBG-1.4 for comparisons
./mvnw package                          # builds target/image-pipeline-1.0.0-all.jar and runs the tests
```

If you prefer to download manually, put the files in `models/`:
`isnet-general-use.onnx` from `https://github.com/danielgatis/rembg/releases/download/v0.0.0/isnet-general-use.onnx`,
and `real_esrgan_x2.onnx` / `real_esrgan_x4.onnx` from `https://huggingface.co/SceneWorks/real-esrgan-onnx`.

### Dependencies (`pom.xml`)

| dependency | why |
|---|---|
| `com.microsoft.onnxruntime:onnxruntime:1.20.0` | CPU inference, native libraries bundled for Windows, Linux and macOS |
| `com.twelvemonkeys.imageio:imageio-webp:3.12.0` | WebP decoding (ImageIO has none) |
| `org.junit.jupiter:junit-jupiter:5.11.3` (test) | tests |

All resampling, alpha handling, EXIF orientation and multipart parsing is plain Java. No OpenCV is needed.
The HTTP endpoint uses the JDK's built-in `HttpServer`.

## 4. Configuration

Settings are taken from system properties (`-Dpipeline.xxx=...`) or from a file
(`-Dpipeline.config=pipeline.properties`). See [`pipeline.properties.example`](pipeline.properties.example).

| key | default | |
|---|---|---|
| `pipeline.segmentationModel` | `ISNET_GENERAL` | `U2NET`, `U2NETP`, `RMBG_1_4` |
| `pipeline.upscaleMethod` | `LANCZOS` | `BICUBIC`, `AI`, `NONE` |
| `pipeline.upscaleFactor` | `2` | `1`, `2`, `4` |
| `pipeline.maxUploadBytes` | 20 MB | rejected with 413 `FILE_TOO_LARGE` |
| `pipeline.maxInputDimension` / `maxInputPixels` | 8000 px / 25 MP | checked from the header **before** decoding |
| `pipeline.minInputDimension` | 16 px | |
| `pipeline.maxOutputPixels` | 16.7 MP (4096²) | the factor is reduced uniformly to fit, so proportions are kept |
| `pipeline.skipRemovalIfTransparent` | `true` | inputs that are already cut out keep their alpha |
| `pipeline.inferenceThreads` | CPU cores | ONNX Runtime intra-op threads |
| `pipeline.aiTileSize` | 256 | tile size for Real-ESRGAN |
| `pipeline.port`, `storageDir`, `maxConcurrentRequests` | 8090, `storage`, 2 | HTTP server |

## 5. Running

**Server and upload page**

Run `serve`, then open **http://localhost:8090/** in a browser. The page lets you pick or drag in **any number
of photos**, choose the upscale method and factor, and process them all (2 at a time). Each photo shows its
status, results can be previewed on a checkerboard, white, black or blue background, and you can download them
one by one or all at once as a ZIP. You can also set the options on the API directly with
`POST /api/images?upscale=lanczos|bicubic|ai|none&factor=1|2|4`.

```bash
java -jar target/image-pipeline-1.0.0-all.jar serve
curl -F "file=@product.jpg" http://localhost:8090/api/images -o product.png -D -     # multipart
curl --data-binary @product.jpg -H "Content-Type: image/jpeg" http://localhost:8090/api/images -o product.png
curl http://localhost:8090/api/images/<X-Image-Id>            # processed PNG again
curl http://localhost:8090/api/images/<X-Image-Id>/original   # the untouched upload
```
Response: `200 image/png` with the headers `X-Image-Id`, `X-Image-Size` and `X-Processing-Time-Ms`. Errors come
back as JSON, for example `{"error":"CORRUPTED_IMAGE","message":"..."}`. The possible codes are `EMPTY_FILE`,
`FILE_TOO_LARGE` (413), `UNSUPPORTED_FORMAT` (415), `INVALID_IMAGE`, `CORRUPTED_IMAGE`, `IMAGE_TOO_LARGE` (413),
`IMAGE_TOO_SMALL` and `PROCESSING_FAILED` (500).

**Command line**
```bash
java -jar target/image-pipeline-1.0.0-all.jar process in.jpg out.png --upscale=lanczos --factor=4
```

**Embedding in another Java application** (for example a Spring controller): create one
`ImageProcessingService` at startup, share it, and call `service.process(bytes)`. It's thread-safe.

## 6. Code layout (`src/main/java/com/udaan/image`)

| class | responsibility |
|---|---|
| `ImageUploadHandler` | HTTP upload/download, multipart parsing, storing originals and processed files separately |
| `ImageProcessingService` | runs the pipeline in order, output-size cap, PNG encoding, timings |
| `ImageDecoder` | validation (size, format, header dimensions, corruption), decoding, EXIF orientation |
| `BackgroundRemovalService` | ONNX segmentation, mask post-processing, applying the matte at original resolution |
| `ForegroundColors` | removes background colour bleed from soft edges and fills invisible pixels with the nearby product colour |
| `ImageUpscalingService` | bicubic/Lanczos (premultiplied RGBA) or Real-ESRGAN (tiled RGB + Lanczos alpha) |
| `Resampler` | streaming separable bicubic/Lanczos/bilinear resampling with low memory use, parallel |
| `PngEncoder` | multi-threaded PNG writer: about 7.7× faster than ImageIO and 25% smaller on a 15 MP cut-out, writes invisible pixels as blank |
| `SegmentationModel`, `PipelineConfig`, `OnnxSessions`, `ImageProcessingException`, `Main` | small supporting types |

Why the pipeline runs in this order (and why there are no halos, black edges or white backgrounds):
- The matte is predicted at the model's resolution, but it is **applied at the original resolution**. The
  colours themselves are never resized before upscaling.
- Edge colours are cleaned **before** any filtering, so the old background can't be smeared into the edge.
- Upscaling filters **premultiplied** RGBA, so transparent pixels contribute nothing. Un-premultiplying divides by
  the exact filtered alpha, not a rounded or clamped one (the tests caught both bugs).
- For AI upscaling, transparent pixels are first filled with the nearby product colour, then RGB goes through
  Real-ESRGAN, alpha goes through Lanczos, and the two are recombined.

## 7. Tests

`./mvnw test` runs 45 tests, about 30 s. Tests that need a model are skipped automatically if it hasn't been
downloaded.

| required case | tests |
|---|---|
| 1. plain background | synthetic ground truth, IoU > 0.97, MAE < 0.01; real perfume bottle has transparent corners and an opaque body |
| 2. complex background | synthetic clutter: product recall > 0.98, IoU > 0.7 (measured 0.76); real sneaker on tiles has all corners removed and the shoe kept |
| 3. transparent PNG | keeps its own alpha (MAE < 0.002 against direct Lanczos), no colour fringe, 2× size; WebP with alpha |
| 4. low resolution | 233×263 at 4× gives exactly 932×1052 |
| 5. high resolution | 4013×3783: output cap respected, aspect ratio within 0.1%; over-limit input rejected |
| 6. fine edges | 1 px and thin-string recall > 0.9; edge colour error < 50% of the naive cut-out (halo test) |
| 7. invalid/corrupted | empty, text, random bytes, truncated JPEG/PNG, garbled PNG, GIF/BMP/HEIC, too small, decompression bomb (30000² header) rejected without allocating its pixels |
| other | Resampler (dimensions, no colour bleed, anti-aliased downscaling), EXIF orientation, AI upscaling x2/x4 (dimensions, alpha, colour), HTTP raw and multipart upload, original stored byte-for-byte, JSON errors, 413 |

**Load testing:** with the server running, run
`node scripts/load-test.mjs <folder> --concurrency=2 [--upscale=lanczos --factor=2]` (Node 18+). It uploads
every image in the folder and reports throughput, p50/p90/p99 latency, errors and, on Windows, the server's peak
memory. `sample-images/` has 50 product photos (public domain/CC0, about 1280 px). For high-resolution tests, use
your own 8–25 MP photos.

The comparative evaluation (segmentation models and upscaling methods) is slower and opt-in:
`./mvnw test -Dtest=PipelineEvaluation -Deval=true`. It writes reports and images to `target/eval/`.

## 8. Known limitations

- **Shadows are not preserved.** These segmentation models treat contact shadows as background. Reliable
  shadow preservation would need a dedicated shadow or matting model or a synthetic shadow, and was left out
  as not reliably feasible.
- **Glass and transparent products** come out opaque, with the old background visible through the glass. A
  segmentation mask can't recover real transparency.
- **Enclosed holes** (a kettle or cup handle in a cluttered scene) sometimes keep the background inside them.
- **Background clutter touching the product** can be kept, as in the synthetic tests and the tile grout line
  next to the sneaker. On plain or studio backgrounds this doesn't happen in our tests. For heavily cluttered
  photos, `U2NET` is cleaner but loses thin parts.
- Edge-colour estimation halves the background bleed, but it doesn't remove it completely on very soft edges
  over busy backgrounds.
- **Formats:** JPEG, PNG and WebP (lossy, lossless and with alpha were tested; animated WebP was not). CMYK
  JPEG, HEIC/AVIF, GIF, BMP and TIFF are rejected with `UNSUPPORTED_FORMAT` or `CORRUPTED_IMAGE`. EXIF
  orientation is applied for JPEG only. Embedded ICC colour profiles are not handled explicitly, and the output
  PNG has no ICC profile, so wide-gamut (for example Display P3) photos may shift slightly in colour.
- JPEGs that the decoder flags with warnings (for example truncated files) are rejected rather than returned
  half-grey. A rare valid-but-quirky JPEG could be rejected too.
- **Performance:** about 1–2 s of CPU per image for ISNet. Requests beyond `maxConcurrentRequests` wait in a
  queue. Expect about 1 GB of RSS per process. AI upscaling is impractical on a CPU (tens of seconds per image).
- The runnable jar is 95 MB because ONNX Runtime bundles native libraries for every platform. Platform-specific
  ONNX Runtime artifacts or excluding unused natives would shrink it.
- The upload endpoint has no authentication or rate limiting. Put it behind your application's own auth when
  integrating.

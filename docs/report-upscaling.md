# Upscaling comparison

Ground-truth test: a 512x512 crop of a real photo is downscaled by the factor (Lanczos, anti-aliased), then upscaled back with each method and compared to the original crop. PSNR (dB, higher = closer to truth). Sharpness = mean gradient magnitude relative to the original (1.0 = as sharp as truth).

| image | factor | method | PSNR | sharpness | ms |
|---|---|---|---|---|---|
| plain_perfume_bottle.jpg | x2 | BICUBIC | 29.78 | 0.44 | 12 |
| plain_perfume_bottle.jpg | x2 | LANCZOS | 29.99 | 0.48 | 3 |
| plain_perfume_bottle.jpg | x2 | AI | 27.54 | 0.50 | 2398 |
| plain_perfume_bottle.jpg | x4 | BICUBIC | 27.14 | 0.23 | 2 |
| plain_perfume_bottle.jpg | x4 | LANCZOS | 27.25 | 0.25 | 4 |
| plain_perfume_bottle.jpg | x4 | AI | 25.80 | 0.41 | 2346 |
| fine_headphones_cable.jpg | x2 | BICUBIC | 35.78 | 0.39 | 7 |
| fine_headphones_cable.jpg | x2 | LANCZOS | 36.01 | 0.44 | 2 |
| fine_headphones_cable.jpg | x2 | AI | 34.33 | 0.51 | 2394 |
| fine_headphones_cable.jpg | x4 | BICUBIC | 33.49 | 0.22 | 2 |
| fine_headphones_cable.jpg | x4 | LANCZOS | 33.58 | 0.24 | 1 |
| fine_headphones_cable.jpg | x4 | AI | 33.61 | 0.27 | 2750 |
| complex_sneakers.jpg | x2 | BICUBIC | 35.66 | 0.85 | 1 |
| complex_sneakers.jpg | x2 | LANCZOS | 36.15 | 0.89 | 2 |
| complex_sneakers.jpg | x2 | AI | 31.36 | 1.01 | 2420 |
| complex_sneakers.jpg | x4 | BICUBIC | 31.01 | 0.68 | 2 |
| complex_sneakers.jpg | x4 | LANCZOS | 31.32 | 0.72 | 2 |
| complex_sneakers.jpg | x4 | AI | 26.55 | 1.16 | 2484 |

Cost on a real cut-out (background already removed):

| input | factor | method | output | ms |
|---|---|---|---|---|
| 640x758 | x2 | BICUBIC | 1280x1516 | 31 |
| 640x758 | x2 | LANCZOS | 1280x1516 | 11 |
| 640x758 | x2 | AI | 1280x1516 | 40213 |
| 640x758 | x4 | BICUBIC | 2560x3032 | 26 |
| 640x758 | x4 | LANCZOS | 2560x3032 | 25 |
| 640x758 | x4 | AI | 2560x3032 | 114066 |

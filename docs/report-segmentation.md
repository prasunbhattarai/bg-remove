# Segmentation model comparison

Synthetic scenes have exact ground truth (1024x1024). IoU at alpha>0.5; MAE = mean |alpha-truth|; string recall = thin (6 px) string + 1 px antenna region.

| model | scene | IoU | MAE | fine-detail recall | ms (mean of 3) |
|---|---|---|---|---|---|
| ISNET_GENERAL | plain | 0.997 | 0.0008 | 0.994 | 938 |
| ISNET_GENERAL | complex #1 | 0.687 | 0.0945 | 0.051 | 819 |
| ISNET_GENERAL | complex #2 | 0.888 | 0.0293 | 0.500 | 836 |
| U2NET | plain | 0.962 | 0.0093 | 0.000 | 347 |
| U2NET | complex #1 | 0.963 | 0.0091 | 0.000 | 338 |
| U2NET | complex #2 | 0.839 | 0.0458 | 0.093 | 333 |
| U2NETP | plain | 0.966 | 0.0082 | 0.006 | 199 |
| U2NETP | complex #1 | 0.951 | 0.0125 | 0.000 | 181 |
| U2NETP | complex #2 | 0.960 | 0.0109 | 0.000 | 146 |
| RMBG_1_4 | plain | 0.998 | 0.0006 | 0.988 | 1040 |
| RMBG_1_4 | complex #1 | 0.518 | 0.2044 | 0.541 | 1099 |
| RMBG_1_4 | complex #2 | 0.518 | 0.2024 | 0.973 | 1154 |

| model | real sample | ms |
|---|---|---|
| ISNET_GENERAL | plain_perfume_bottle.jpg | 932 |
| ISNET_GENERAL | fine_headphones_cable.jpg | 947 |
| ISNET_GENERAL | complex_sneakers.jpg | 949 |
| ISNET_GENERAL | complex_coffee.jpg | 939 |
| ISNET_GENERAL | lowres_headphones.jpg | 821 |
| U2NET | plain_perfume_bottle.jpg | 538 |
| U2NET | fine_headphones_cable.jpg | 410 |
| U2NET | complex_sneakers.jpg | 451 |
| U2NET | complex_coffee.jpg | 472 |
| U2NET | lowres_headphones.jpg | 493 |
| U2NETP | plain_perfume_bottle.jpg | 244 |
| U2NETP | fine_headphones_cable.jpg | 258 |
| U2NETP | complex_sneakers.jpg | 264 |
| U2NETP | complex_coffee.jpg | 289 |
| U2NETP | lowres_headphones.jpg | 157 |
| RMBG_1_4 | plain_perfume_bottle.jpg | 1143 |
| RMBG_1_4 | fine_headphones_cable.jpg | 1343 |
| RMBG_1_4 | complex_sneakers.jpg | 1215 |
| RMBG_1_4 | complex_coffee.jpg | 1229 |
| RMBG_1_4 | lowres_headphones.jpg | 1353 |

| edge colours (ISNet, plain scene) | mean RGB distance to true product colour |
|---|---|
| naive (keep original pixel colour) | 151.0 |
| with edge-colour estimation | 71.8 |
| pixels measured | 2229 |

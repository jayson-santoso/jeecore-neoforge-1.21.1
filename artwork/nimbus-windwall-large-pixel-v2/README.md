# Coarse large windwall

before.png preserves the prior native64x64 sprite. windwall-large.png is the imagegen simplification using the gust_ring pixel style as reference, normalized to native32x32 with nearest-neighbor downsampling, the exact existing three-color palette, and binary alpha.

Runtime source: textures/effect/nimbus_gust_ring_large.png (32x32). Runtime atlas: native small tiles plus a nearest-neighbor 2x copy of the large tile, preserving coarse pixels in a 192x64 atlas. The renderer crops transparent side padding and mirrors alternate faces at connected corners.

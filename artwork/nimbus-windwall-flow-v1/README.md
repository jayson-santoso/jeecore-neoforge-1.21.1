# Nimbus windwall variants

- windwall-original.png: supplied 64x64 windwall.png, unchanged pixel data.
- windwall-variant.png: imagegen variant, reduced with nearest-neighbor sampling to 64x64 and normalized to the source three-color palette with binary alpha.
- Runtime atlas: two native 64x64 tiles packed side by side at textures/effect/nimbus_gust_ring_atlas.png.
- One shared scrolling coordinate around all four square sides alternates these tiles; texture boundaries are split explicitly. The midpoint hoop counter-flows. Existing world-space flutter joins at the four corners.
- Source images are static; motion is supplied by continuous UV flow and world-space flutter, without crossfading between two stationary faces.

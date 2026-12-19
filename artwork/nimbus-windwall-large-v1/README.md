# Large windwall sprite

source.png preserves the supplied two-wisp reference. windwall-large.png is the imagegen recolor, reduced nearest-neighbor to 64x64 and normalized to the small-ring exact three-color palette and binary transparency. Runtime asset: textures/effect/nimbus_gust_ring_large.png.

The runtime atlas is now 192x64: original small ring, small variant, dedicated large ring. The large ring uses full local face UVs with vertical padding around rows 19-49, keeping the two-wisp silhouette intact. Its existing taper, corner gaps, flutter, counter-rotation, and glow remain. Small rings retain their scrolling material coordinates.

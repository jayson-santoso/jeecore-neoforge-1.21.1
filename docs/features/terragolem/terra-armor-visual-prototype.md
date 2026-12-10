# TerraArmor visual implementation

TerraArmor activates through the Terragolem secondary ability key. The authored armor model grows during activation and drops away when the active period ends.

## Authored resources

The editable source is `artwork/terra-armor/terra-armor-prototype.bbmodel`. Run `python scripts/assets/import-terra-armor-model.py` after saving edits. Optional `--mirror-left` and `--mirror-left-shin` flags mirror the respective left guard onto the right. Source backups remain under the artwork directory. The latest import retains 10 cuboids per shin, 9 per forearm, 9 mask cuboids and 8 embedded textures.

The renderer loads `models/entity/terra-armor.json` and `textures/entity/terragolem/terra-armor*.png` from the mod namespace. Authored geometry, offsets, material selection and face UVs are preserved without resizing. Forming sections interpolate their source UVs, and settled meshes use the original cuboids. Falling snapshots preserve all materials. No external model/animation dependency is required.

## Formation and disappearance

Physical growth reaches 1.30x and entity/block interaction ranges grow proportionally over 30 ticks (1.5 seconds). Activation checks the fully grown standing collision box and breaks intersecting blocks only when their hardness is below obsidian (50). Obsidian-hard, harder, unbreakable, protected, entity, border, or unloaded-region obstructions reject activation. All blockers and break-event permissions are checked before any block is removed. Growth rechecks clearance during its 30-tick transition; fully formed armor does not keep clearing terrain. Broken blocks use vanilla drops and break effects. Owned transient modifiers compose with unrelated scale/range effects and clean up on invalid lifecycle state.

Limb guards assemble in larger sections, with three deterministic group orders, varied fill directions, discrete growth steps and a pronounced damped settling bounce. Each shin, bracer and the mask has its own formation sound cue aligned to the start of its appearance. The face starts at tick 20 (1 second), uses this same chunk-generation style rather than whole-piece popping, and finishes at tick 34 (1.7 seconds). The bounce affects appearance only; physical size/reach remain smooth.

Deactivation snapshots actual formation age, so only already visible sections detach. Third-person pieces freeze their current world pose, fall with gravity, tip outward, meet nearby ground and fade over 14 ticks. Subsequent player movement does not drag them along. Debris is bounded and clears on world changes.

## First person

A client mixin draws the bracer after vanilla prepares the arm pose. Only the empty main-hand arm receives it, respecting left/right main-hand preference. Offhand bracers remain hidden, as do bracers while a main-hand item is equipped. The same formation/bounce plays in first person. On deactivation, the visible bracer freezes its arm-space pose and drops/fades out of view independently of later swings. A separate first-person overlay suggests the face mask around the edges of the camera, as described below.

## Scope and verification

The Terragolem secondary key activates TerraArmor. Activation requires at least 20 heat; the heat pool acts as its damage buffer, and the ability adds 6 armor and uses Terragolem's zero-heat movement penalty (25% below unmodified base speed). It grows to 1.30x over 1.5 seconds, starts its 60-second cooldown when it ends, and remains active for 5 seconds after heat reaches zero. Primary is locked while active. The piercing melee shockwave mechanics are implemented with a ground-level block-dust backblow; a custom curved shockwave mesh remains deferred.

All related source identifiers, resource IDs/paths, model filenames, scripts, docs and temporary commands use TerraArmor / terra-armor naming. Generated stale class/resource copies are removed before packaging. Compilation and packaging are performed for changes; tests and client launches are left to the user as requested.

## First-person mask overlay

A code-rendered pixel rim now emulates the mask without placing the 3D head geometry over the camera. It is restricted to the local player's first-person view and draws behind the ordinary HUD. The center remains open; the brow, cheek edges and corners are translucent.

Pixel blocks use the head's synchronized activation timeline, deterministic fill pattern, section steps and bounce. They start with the mask at tick 20 and complete by tick 34. Once complete, a single brief red flash and expanding horizontal scan lines emulate an analog display turning on. The flash peaks at about 12% opacity, eases into a persistent roughly 2% red tint, and does not loop. Rim pixels also ease toward muted red. The effect fades with the 14-tick deactivation and clears with test state/world changes. Switching cameras does not restart the startup effect.

Compilation and packaging succeeded. No tests or client launch were performed; appearance tuning stays with the user.

The rim follows an angular brow, tapered cheeks, and pointed jaw while leaving the center open. Startup uses brighter two-pixel scan sweeps with soft layered glow; subtle scrolling scan lines remain while powered. The full-screen red tint remains low-opacity.

At full size, grounded movement adds lower layered stone footfalls at a slightly wider travel interval than the previous cadence. Sprint jumps also trigger the Terragolem footfall on landing; in full armor this includes the stone layers and a brief subtle camera shake for the wearer and nearby players, fading with distance up to 8 blocks.

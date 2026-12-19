# Nimbus directional Gust

Hold the existing secondary binding (V by default) to charge Gust. Release early to fire at the current charge; holding for 24 ticks / 1.2 seconds automatically fires at full charge. A quick tap produces the baseline strength, now reduced by 30%. One press produces one cast; continuing to hold after automatic release does not restart charging. The existing 110-tick / 5.5-second secondary cooldown starts when the gust fires.

## Direction and force

Gust selects living entities inside an eight-block range and a 120-degree forward cone, using Nimbus's current aim when released. Behind/side targets and targets beyond the range are excluded. Solid blocks obstruct the effect. The cone follows pitch as well as yaw.

The original distance curve is retained: `sqrt(1 - distance / 8)`. Baseline horizontal force is 1.75 times this falloff, directed radially away from Nimbus; baseline upward lift is 0.875 times the falloff. Both are 30% lower than before. Charge scales both by `1 + 0.75 * charge`, from 1.0 to 1.75. Full charging increases force without extending reach. Existing push trails and velocity synchronization remain. Nimbus and affected targets are extinguished; rear/occluded entities are not.

## Charge and visual feedback

Tracking players and the caster receive entity-specific charging-state synchronization; HUD and FOV feedback apply only to the caster. While charging, the secondary HUD box displays only a rising blue fill, keeping the normal white border and Nimbus colors. There is no charge label, percentage, or border pulse. Release returns it to its normal cooldown display; cancellation returns it to ready. HUD progress interpolates between ticks using the server's charge start time.

Activation adds a brief camera jolt. Sustained camera shake ramps from subtle to moderate over the charge, and release adds a stronger impulse proportional to charge and proximity (fading out four blocks from the release). Camera offsets do not change the server aim direction. Charge sound uses a quiet Breeze inhale; release uses a stronger/lower wind-charge burst as charge increases.

Release retains its pale-blue/white shell and five to six narrow meridian streaks inside the 120-degree forward cone. The shell expands over twelve ticks with its original easing and fade. The procedural curved bands are replaced by two to four aim-aligned sprite planes on cross-sections of that shell. They alternate the supplied gust.png and gust1.png, copied unchanged as nimbus_release_gust.png and nimbus_release_gust1.png: each is a 64x576 sheet with nine 64x64 frames, played once over 12/1.10 ticks (10% faster than the original twelve ticks) with slightly offset phases. Layers counter-rotate at varied speeds, appear with a small scale overshoot over three ticks, and ease outward, retain their opacity until a quarter-tick before their final frame begins (about tick 9.45 for the first layer), then smoothly fade through tick sixteen so the complete animation remains visible. The final frame lingers during that fade. The delayed outer rims now use the unchanged 64x64 gust_ring.png as nimbus_release_gust_ring.png. One rim starts after two ticks; full charge adds a second after four ticks. Each expands over five ticks with a gentle rotation and sine-shaped opacity fade. Sprite colors remain neutral, with nearest-neighbor sampling, half-texel UV insets, back-to-front sorting, standard alpha blending, and no depth writes. All effects retain the captured release aim and clear on world unload; the burst expires within sixteen ticks. Ground clouds, sound, camera feedback, and gameplay remain unchanged.

Manual checks for the release sprites: compare tap and full-charge casts; verify the nine-frame animation, slight bounce, opposing rotation, smooth fade, and one/two delayed rims. Check horizontal and vertical aim, first and third person, bright and dark backgrounds, and overlapping casts. Confirm the shell, lengthwise streaks, and ground clouds still render.

FOV squeezes quickly over the first seven ticks toward 0.82, deepening to 0.70 at full charge. Confirmed release ramps to a 1.20-1.32 multiplier over 1.5 ticks, then returns to normal over six ticks. Smoothstep easing keeps the faster jolt continuous. Cancellation settles back over five ticks without a release jolt. The release packet identifies the caster so observers do not receive this FOV effect. These multipliers compose with existing ability FOV effects and reset on world unload.

During charging, exactly three semi-transparent square hoops wrap around the player body center. Each hoop consists of four flat panels using the latest supplied windwall.png, copied unchanged as the 64x64 texture at textures/effect/nimbus_gust_ring.png, plus a matching 64x64 nimbus_gust_ring_variant.png. The variant retains the exact three opaque palette colors and transparent background. These two small-ring textures and the dedicated large-ring sprite are packed without rescaling in the 192x64 nimbus_gust_ring_atlas.png. The former solid extruded ring geometry is removed. Adjacent sides reuse identical corner positions. UVs frame the visible horizontal wisp with transparent vertical padding, and nearest-neighbor filtering preserves the pixel art. The sprite core uses normal alpha blending, back-to-front sorting, and no depth writes. The shader retains the new gray-blue palette without the former blue-contrast amplification.

The three hoops have different radii, tilts, height offsets, phases, and speeds, with the middle hoop counter-rotating. They grow from 1.5% scale at the torso center over eight ticks, with sides about 26% shorter than the first sprite version. The simplified texture uses two fuller wisps, four flat colors with broad contiguous shading blocks, and fewer transparent gaps; band heights now vary strongly, with the middle consistently tallest. Spin and wobble increase toward maximum charge. Core opacity rises linearly from 50% to 90% with charge, before entry/exit and first-person visibility fades; opacity shimmer no longer lowers the full-charge peak. Each side stretches the wind streak across eight connected render strips. A shared material coordinate scrolls the alternating original/variant tiles around the entire four-sided perimeter, accelerating with charge and reversing for the middle hoop. Strips split exactly at texture wrap boundaries, so a streak crosses a geometric corner continuously without restarting or stretching across a UV wrap. The four-side loop contains two full original/variant cycles and closes at the final corner. Two traveling waves move those strips with charge-dependent amplitude and different phases per hoop; shared corner offsets keep the square closed. The supplied source PNG remains unchanged, with nearest-neighbor sampling and UVs covering its visible 26-38 pixel rows plus padding. The variant has different wispy curls; subtle traveling geometry waves, spin, and tilt keep both alive. A neutral additive overlay follows the same animation, strengthening from 13% to 36% of core opacity with a quadratic charge ramp; its height expands from 1.8x to 2.25x band height near maximum charge. The separate sky-blue torso glow and its geometry are removed. Hoops follow interpolated body position and height; upper panels fade near the local first-person camera. Release/cancellation expands and fades them over five ticks. Death, gene changes, stale state, and world unload clear them.

Release also emits eight to fourteen fast vanilla cloud particles from nearby floor surfaces found by downward collision rays. Their velocities fan forward with a small upward component relative to the aiming direction. When no floor is found within four blocks, that particle is skipped.

## Input and lifecycle

Server state owns charge duration, release strength, cooldown, and hit selection. Press/release/cancel/hold-update payloads report input, never client-computed strength or target lists. Hold updates arrive every ten ticks; loss for over twenty ticks cancels rather than leaving a stuck charge. Menu/focus loss cancels locally. Death, disconnect, gene changes, dimension changes, respawn/entity replacement, and server stop invalidate or clear the charge. Aborting does not spend the secondary cooldown. Other genes retain their existing secondary input behavior.

## Verification

Headless cases cover arc/range exclusion, the original distance curve, full-charge scaling, directional extinguishing, arc boundary, wall obstruction, early release, cooldown, automatic single release, release-time aiming, cancellation/gene changes/missing hold updates, and directional payload round trips. The existing spore, heal light, Terragolem, and Infernal regressions remain in the suite. Camera feel, HUD readability, and spherical cap appearance require graphical playtesting.

Validation includes Gradle build, the Infernal regression checks, and the 47 required GameTests, including horizontal/lift reduction and caster identity in the release payload.



The square-ring and visual-density revision passes Gradle build and the Infernal regression checks. It changes client rendering only; the last gameplay run passed all 47 required GameTests.




## Glide boost wind wake

The old pair of circular boost rings is removed. A backward-facing spherical section now shares the Gust renderer, including its curved wind bands and fast delayed shockwave rims, with a 5.5-block visual reach and a sixteen-tick lifetime. Twelve vanilla cloud particles shoot backward in a narrow fan from behind the launch position. They replace the old nondirectional cloud puff; existing flash, boost trail, shake, FOV, sound, resource cost, and movement behavior remain.

The server includes launch position and look direction in the boost visual packet. Clients use the negative of that captured direction for both the curved wake and clouds, including when boosting vertically. Looking elsewhere after launch does not rotate the existing wake. World unload clears boost bursts and their tracked visual state. The payload regression checks exact origin/direction round trips.


The sprite-hoop revision is verified by Gradle build and regression checks for the three-by-four layout, exact corner closure, rigid square sides under rotation, bounded transparency, acceleration, and complete release fading. In-game appearance still requires visual playtesting.

The middle band always remains more than twice as tall as either outer band, including entry and pulsing. Outer bands use markedly different heights; pulse amplitude stays bounded so the height ordering never flips. The subtle additive edge glow is stronger, while the separate torso-center glow remains removed.

The tallest middle charging hoop uses a 50% larger radius, giving its tall windwall sprite a more proportional horizontal span. The matching glow overlay follows the enlarged hoop.

The tallest middle hoop now uses four separate pointed wisps: each side is inset by 7% at both ends, and its height tapers sharply to a point over the outer 22% of its length. The glow follows the same taper and corner gaps. Scrolling textures still flow through each wisp; smaller hoops retain their connected perimeter.

Latest proportion adjustment: the large middle windwall is 25% shorter and 20% wider than the pointed-end revision (base half-height 0.18, radius multiplier 1.8). It remains the tallest ring, with the same pointed ends and corner gaps.

The large middle ring now uses the supplied two-wisp image, recolored and normalized to the same three opaque RGB colors as the small rings: #FFFFFF, #F2F6FF, and #D6E0F4. The native 64x64 asset is nimbus_gust_ring_large.png, occupying the third atlas tile. Its broader vertical UV region preserves both wisps. Each large face displays the full silhouette with fixed local UVs, retaining the existing shorter/wider proportions, pointed taper, corner gaps, traveling geometry flutter, rotation, and matching glow. Small-ring texture scrolling and palette remain unchanged.

Latest large-ring adjustment: removed the corner gaps and geometric end taper; every wisp now stretches across the full side. Alternating faces mirror the dedicated sprite and sample matching edge pixel columns at shared corners, keeping the artwork connected. The radius multiplier is reduced from 1.8 to 1.65 (about 8% smaller). Its short height, palette, flutter, and glow remain.

The dedicated large-ring sprite is now native 32x32, simplified toward the crisp stepped pixel style of gust_ring. It retains the exact small-ring palette, two wisps, and transparent background. The atlas uses a nearest-neighbor 2x copy in its existing 64x64 slot, so all visible pixels stay coarse without filtering. UVs sample the first/last occupied pixel columns and mirror alternate faces to preserve connected corners. Radius, height, flutter, and glow are unchanged.

The forward ground fan on Gust release now emits the shared translucent Nimbus cloud puffs instead of vanilla CLOUD particles. It retains its original floor raycasts, 8-14 attempts, release direction, and launch velocities, with randomized puff size, 24-50% peak opacity, gentle growth, and a 36-48-tick fade.

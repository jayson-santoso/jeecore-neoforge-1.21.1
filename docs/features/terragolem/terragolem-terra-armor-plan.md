# Terragolem secondary: TerraArmor

**Status:** Implemented and bound to Terragolem's Alternative ability key. In-game testing and balance review remain with the user.

## Current rules

| Area | Implemented behavior |
| --- | --- |
| Activation | Requires Terragolem, at least 20 heat, a ready cooldown, no overheat lock, no conflicting ready-up action, and sufficient space for the full growth. Activation converts the entire heat bar into temporary absorption at 40 heat per full heart. |
| Active time | TerraArmor lasts at most 60 seconds from activation. Damage depletes the armor hearts, and reaching zero starts up to 5 seconds of grace within that limit. The time limit removes any remaining armor hearts and ends the shell immediately. |
| Damage buffer | Damage is reduced normally and spends vanilla absorption before TerraArmor hearts. Excess damage passes through to health. A hit absorbed by TerraArmor scatters mud brick debris around Terragolem, plays a mud brick break with quieter shield and anvil layers, and suppresses hit knockback. |
| Defense and movement | Adds 6 armor points. During formation, movement is half of Terragolem's normal zero-heat speed. Once the mask finishes at tick 34, Terragolem returns to that normal speed for the rest of the active and grace phases. |
| Growth and reach | Uses Minecraft's built-in `Attributes.SCALE` to reach 1.30× over 30 ticks. Entity and block interaction ranges scale proportionally. |
| Beams and cooldown | Both beams are blocked while TerraArmor is active. Press Alternative again to end the armor early and discard its remaining hearts. Manual shutdown reduces the 60-second cooldown by up to 30 seconds based on how much of a full bar's worth of absorption remains. With half a full bar's worth remaining the cooldown is 45 seconds. Natural and forced shutdowns start the full cooldown, which persists through death, dimension changes, logout, and server restarts. |

Activation failures use red action-bar text and a bass cue. The low-heat message is `Not enough heat`. The command `/jeecore cooldown clear [target]` resets both ability cooldown slots and stored Infernal/TerraArmor cooldown values, then syncs the HUD.

## Room and lifecycle handling

Before growing, the server checks the fully grown standing hitbox against loaded chunks, world border, entities, and actual block collision shapes. It preflights all obstructing blocks, then breaks them with vanilla drops only when hardness is nonnegative and below obsidian, the player can interact, and break events allow it. Obsidian-hard, protected, unbreakable, unloaded, entity, or border obstructions reject activation without starting cooldown. The scan is capped at 4,096 positions and 128 block breaks. Clearance is checked again during the 30-tick growth.

Death, logout, dimension change, gene change, invalid player state, or an obstructed growth transition ends the active shell and removes its absorption hearts, modifiers, visuals, and target leases. The cooldown starts when the active state ends.

## Melee proc and Concussion

Eligible direct melee hits on non-player targets have a 40% chance to trigger the empowered hit. The implementation multiplies the incoming damage amount by 1.35, applies Concussion to the struck target if eligible, then sends the wave forward from that target. Direct eligible hits also receive 1.35× knockback.

The piercing wave travels up to 4 blocks past the struck target, occupies a 2-block-wide lane, and can hit at most five targets total including the direct target (up to four additional mobs). It excludes players, avoids hitting the primary target twice, and checks block line-of-sight to each wave target. Additional targets take 50% of the empowered incoming amount. Wave hits do not recursively proc.

Newly concussed targets are propelled forward at 0.9 horizontal velocity with 0.3 upward velocity. Concussion prevents walking and jumping for 3 seconds while allowing the launch velocity to carry through the first 10 ticks. An already concussed target is not refreshed or relaunched; a 1-second immunity tail follows the effect. The existing orbiting CRIT particles identify the stun.

The proc also plays a layered Breeze burst, knockback, and high-pitched zombie wooden-door-break sound. Eight block-matched dust-pillar particles travel forward along the ground beyond the struck target. A light brown impact flash marks the struck mob for up to 6 ticks, and staggered streaks fan out at 30 degrees on both sides of the wave. Two translucent rings share the impact origin. The impact flash, side streaks, and rings share a light brown tint that varies slightly with each strike. The larger ring starts at 55% opacity and travels toward a point 6 blocks away over 9 ticks. The smaller ring starts at 75% opacity and travels toward a point 4 blocks away over 13 ticks. Both are fully transparent at 95% of their travel.

## Enemy diversion

During TerraArmor, every 20 ticks the server checks for ordinary hostile mobs within 10 blocks that are already targeting another valid player, are not allied to Terragolem, and have line of sight. Eligible mobs are redirected to Terragolem under an 80-tick lease. Warden, Ender Dragon, Wither, Piglins, and Piglin Brutes are excluded. Leases end with the shell, expiry, or invalid caster; the manager does not restore an old target.

## Visuals and HUD

The authored Blockbench shin guards and bracers form from pixel sections over 1.5 seconds. The mask starts at 1 second and completes at 1.7 seconds. Formation starts with a low deepslate crack, uses mud brick and deepslate impacts for the guards, and finishes with a netherite hit and lock sound for the mask. On deactivation, visible pieces drop and fade over 14 ticks. In first person, the screen briefly fades to black as the mask seals, then reveals a narrower field of view and a dark visor rim with red scan lines. The screen fades to black again during deactivation and reveals the player's usual field of view.

The T slot brightens while TerraArmor is active. On activation, the heat bar drains and sends pixels toward the orange-red absorption hearts as they fill in beside the regular hearts. TerraArmor hearts shine, show half-heart damage, and disappear as they are spent. Absorbed hits briefly shake the first-person visor and add a burst of analog static. When the last TerraArmor heart is depleted, the Wither's block break sound plays at pitch 1.6 and the view flashes pale red twice in quick succession. During grace, the bright HUD overlay drains and the mask shows a lightly red tinted crack texture with rolling scan lines and short bursts of static near the edges. The one-minute timeout plays the standard removal animation. The ordinary cooldown display returns when the shell ends.

## Remaining review

The user handles in-game testing. Review the heat transfer and heart visibility at different GUI scales, how strongly the 0.9 velocity moves different mobs, the ground dust visibility on varied terrain, mob-target lease behavior, and physical growth and reach in tight spaces.

# Skill tree

One tree per Origin, paid with Elemental Shards from the Jeetils mod. The key is `;` (Skill Tree in the key settings).

Everything about the upgrades is in `src/main/resources/data/jeecore/skill_tree.json`: names, texts, prices, places, icons and what they do. A datapack or `kubejs/data/jeecore/skill_tree.json` can replace the file, and `/reload` reads it again. A mistake in the file is written to the log and the last good tree stays. All upgrades and prices are placeholders for now.

- `"enabled": false` switches the tree off. Upgrades do nothing and every ability is unlocked.
- `"lock_secondary": false` keeps the tree and unlocks the secondary ability for everyone.
- `after` lists the upgrades before this one. Owning one of them is enough.
- `effect.type` is `cooldown` (`target` is `primary`, `secondary` or `special`, `amount` 0.1 is 10% shorter, 60% together at most), `unlock` (`target` is `secondary`) or `attribute` (`target` is the attribute id, with `amount` and `operation`).
- `icon` is an item id or the path of a 16x16 PNG.

Commands for ops: `/jeecore skills grant <player> <upgrade or all>` and `/jeecore skills reset <player>`. A reset gives no shards back.

Without Jeetils there are no shards, so the tree is off and every ability is unlocked.

## Taking it out

Delete `core/skilltree/`, `skill_tree.json`, this file and the `skill_tree` and `skills` lines in `en_us.json`. Then follow the compiler: every other line that names `Skills` or `ClientSkills` belongs to the tree.

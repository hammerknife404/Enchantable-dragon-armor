# Dragon Armor Enchantments

Makes [Ice and Fire: Community Edition](https://github.com/IAFEnvoy/IceAndFire-CE)'s dragon armor enchantable with
books at an anvil. NeoForge 1.21.1; needs Ice and Fire CE 2.2.3 and nothing else. Any addon's dragon armor works too.

| Piece | Per rank | Maxed |
|---|---|---|
| Head | Protection 3 · Thorns 5 · Respiration 4 | 12 + 15 + 12 = **39** |
| Neck | Protection 5 · Thorns 7, then 6 | 20 + 19 = **39** |
| Body | Protection 5 · Thorns 7, then 6 | 20 + 19 = **39** |
| Tail | Protection 3 · Thorns 5 · Depth Strider 4 | 12 + 15 + 12 = **39** |

- Costs are in levels. Fire, Blast and Projectile Protection cost the same as Protection, and a piece takes one of the four.
- There's no prior-work penalty and upgrades pay only the difference, so the order never matters. Renaming with a book is free.
- One piece at a time: a stack of armor is refused.
- Thorns does half of vanilla's damage, to whatever lands a blow. Magic, projectiles, explosions and breath don't set it off.
- Harvesting your tamed dragon's corpse gives its armor back, a piece a click, where Ice and Fire deletes it with the
  corpse. If the corpse goes any other way, or the dragon is removed by `/kill`, what's left on it drops. Wild dragons give none.

## Settings

`config/dragonarmorenchants-server.toml`, or the Config button in the mods list: a switch for each enchantment, Thorns'
damage and pieces, whether a corpse gives its armor back, and the costs (overall, a discount for copper, iron, silver and gold, and one for the specialized Protections).

Tags for packs: `dragonarmorenchants:dragon_armor_head` / `_neck` / `_body` / `_tail` and `discounted_metals` (items), and
`no_thorns` (damage types).

## Building

- `./gradlew build` builds the jar and runs the unit tests.
- `./gradlew runGameTestServer` runs the in-game tests, against Ice and Fire itself.

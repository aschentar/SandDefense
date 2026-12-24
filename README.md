# SandDefense

An addon for [ProjectKorra](https://projectkorra.com) that adds seven defensive, control and movement abilities and one combo for Sandbenders.

[![Status: Beta](https://img.shields.io/badge/status-beta-yellow.svg)](#known-issues)
[![License: LGPL v2.1](https://img.shields.io/badge/license-LGPL--2.1-blue.svg)](LICENSE)
[![Server: Purpur 1.21.11](https://img.shields.io/badge/tested%20on-Purpur%201.21.11-green.svg)](https://purpurmc.org)

SandDefense is a beta addon. I tested it on my own server running Purpur 1.21.11, but not every situation. If something breaks, please open an [issue](https://github.com/aschentar/SandDefense/issues). Follow the repository for updates.

I have played a lot on bending servers, and Earthbending is my favorite element. I am also developing my own bending-themed project, and I want to keep building in this direction. I hope you like SandDefense. If you have suggestions, get in touch through [Issues](https://github.com/aschentar/SandDefense/issues) or by email: Aschentar@macaw.me.

## Abilities

| Ability | How to use |
| :--- | :--- |
| **SandArmor** | Sneak while standing on sand or sandstone. You get sand armor, Speed and Resistance for 30 seconds (configurable). |
| **SandShield** | Hold sneak to raise a dome of sand. It pushes away every living entity, deflects arrows and other projectiles, and stops enemy bending attacks such as FireBlast, EarthBlast or AirSwipe. Left-click to throw a disc that does the same in front of you. The shield has limited durability and breaks when it runs out. |
| **DustVeil** | Left-click to raise a curved wall of dust. Projectiles lose speed when they cross it, and entities that walk through get blindness and slowness. |
| **DuneDrift** | Left-click on sand to dash. Sneak to start or stop surfing across sand, red sand and sandstone. |
| **Quicksand** | Look at sand within 12 blocks and left-click. After a short delay a zone with a 5-block radius slows enemies standing on sand and weakens their jumps. |
| **SandGrip** | Look at an enemy standing on sand and left-click. A hand of sand holds them for a moment and drags them towards you. |
| **SandStep** | Stand on sand, look at sand within 15 blocks and sneak. You crumble into sand, turn invisible to other players and reappear at that spot after a short delay. An unbroken walkable stretch of sand must lead there. |
| **SandBurial** (combo) | Left-click with DustVeil, then sneak with SandShield. Both collapse into a wave that damages, throws back and blinds enemies. |

### SandArmor

<img width="1280" height="720" alt="SandArmor" src="https://github.com/user-attachments/assets/b5d339a3-b613-4556-a9a0-5835bf9ffb35" />

### SandShield

<img width="1280" height="720" alt="SandShield" src="https://github.com/user-attachments/assets/0206979f-7211-4fd8-8c99-48d06fad06c6" />

<img width="1280" height="720" alt="SandShield2" src="https://github.com/user-attachments/assets/513403ba-15fe-4389-af76-3fa5d3c5bd58" />

### DustVeil

<img width="1280" height="720" alt="DustVeil" src="https://github.com/user-attachments/assets/d62cf1e5-2fe9-47ea-a812-75f0c1dda45e" />

<img width="1280" height="720" alt="DustVeil_DuneDrift" src="https://github.com/user-attachments/assets/a7062aca-8f01-4c61-86e1-69b0684ffcb3" />

### DuneDrift

<img width="1280" height="720" alt="DuneDrift" src="https://github.com/user-attachments/assets/cc1e36f0-7dd6-4bb9-a55a-28f05d55e9f3" />

### Getting started

The abilities belong to the Sand subelement of Earthbending, so a player needs Earthbending and Sand to use them. Bind an ability to a slot with `/bending bind <ability>`, for example `/bending bind SandArmor`. `/bending help <ability>` shows what each one does.

**SandBurial** is a combo, so you do not bind it. Bind DustVeil and SandShield, stand on sand, left-click with DustVeil, then switch to SandShield and sneak while the wall is still up. `/bending help SandBurial` shows the steps in game. If players without OP cannot use it, give them the `bending.ability.SandBurial` permission.

Cooldowns, durations, speeds and most other values can be changed in ProjectKorra's own `config.yml`, see [Configuration](#configuration).

## Configuration

On first start the addon writes its defaults into ProjectKorra's `plugins/ProjectKorra/config.yml`, under `ExtraAbilities.<AbilityName>`. Times are in milliseconds unless the name says `Ticks`. Reload with `/bending reload`. When you update the addon, new keys are added automatically and your existing values are kept.

| Ability | Setting (default) |
| :--- | :--- |
| **Shared** | `ExtraAbilities.SandDefense.DustColor.Red/Green/Blue` (218/197/139): colour of armor and dust particles |
| **SandArmor** | `Cooldown` (20000), `Duration` (30000), `SpeedAmplifier` (0), `ResistanceAmplifier` (0), `EffectDurationTicks` (40), `EffectRefreshTicks` (20), `ParticleIntervalTicks` (3). An amplifier below 0 disables that effect |
| **SandShield** | `Cooldown` (7500), `DomeDuration` (6000), `DiscDuration` (1600), `DomeRadius` (2.8), `DiscRadius` (1.8), `DiscDistance` (1.4), `Damage` (1.0), `DamageIntervalMillis` (800), `Knockback` (0.42), `KnockbackVertical` (0.18), `DiscKnockbackMultiplier` (1.3), `DiscKnockbackVertical` (0.2), `EarthSourceRange` (3.0), `BlindnessTicks` (45), `BlindnessAmplifier` (0), `SlownessTicks` (45), `SlownessAmplifier` (1), `CasterSlowTicks` (10), `CasterSlowAmplifier` (1), `DeflectProjectiles` (true; false removes arrows instead), `ProjectileMinSpeed` (0.6), `BlockAbilities` (true), `AbilityDurability` (100.0), `AbilityDrain` (20.0; 0 = unlimited), `RotationSpeed` (18.0), `ParticleIntervalTicks` (1), `SwirlColor.Red/Green/Blue` (235/215/160) |
| **DustVeil** | `Cooldown` (8000), `Duration` (7000), `Durability` (140.0), `ProjectileDrain` (15.0), `WallWidth` (8.0), `WallHeight` (3.5), `WallCurve` (0.06), `ColumnSpacing` (0.8), `RowSpacing` (0.7), `CenterDistance` (3.0), `HitboxRadius` (0.8), `CollisionIntervalTicks` (2), `ParticleIntervalTicks` (1), `ParticleSize` (2.0), `ProjectileSlowFactor` (0.05), `ProjectileFallSpeed` (-0.15), `BlindnessTicks` (30), `BlindnessAmplifier` (0), `SlownessTicks` (30), `SlownessAmplifier` (1) |
| **DuneDrift** | `Cooldown` (6000), `Duration` (6000), `SurfSpeed` (0.5), `DashForce` (2.1), `HoverHeight` (0.5), `OffSandTicks` (6), `RequireSneak` (false), `DashMinVertical` (0.32), `DashTicks` (8), `RayStartOffset` (0.6), `RayLength` (3.6), `MaxStepUp` (1.1), `SandReach` (1.6), `TrailLifetimeTicks` (12), `MaxTrailBlocks` (28), `DashTrailPerTick` (3), `SurfTrailPerTick` (2) |
| **Quicksand** | `Cooldown` (10000), `Duration` (5000), `Warmup` (500), `Radius` (5.0), `Range` (12.0), `JumpMultiplier` (0.5), `SlownessAmplifier` (1) |
| **SandGrip** | `Cooldown` (9000), `Range` (14.0), `Damage` (1.0), `HoldTime` (500), `PullStrength` (1.4), `PullLift` (0.35), `HitPetsAndVillagers` (true) |
| **SandStep** | `Cooldown` (8000), `Range` (15.0), `Delay` (500) |
| **SandBurial** | `Cooldown` (15000), `Radius` (6.0), `ExpandSpeed` (0.6), `Damage` (2.0), `Knockback` (1.2), `Knockup` (0.4), `BlindnessTicks` (40), `HitPetsAndVillagers` (true) |

SandShield pushes away every living entity (players and mobs) and deflects arrows and other projectiles. It also takes part in ProjectKorra's collision system, so enemy bending attacks such as FireBlast, EarthBlast or AirSwipe are stopped by the dome or disc. Each hit drains `AbilityDrain` from `AbilityDurability`, and the shield breaks when it reaches 0.

Which blocks count as sand or earth is decided by ProjectKorra, not by this addon: see `Properties.Earth.SandBlocks` and `Properties.Earth.EarthBlocks` in the same file. With the default ProjectKorra lists, sand, red sand and (red) sandstone work; smooth, chiseled and cut sandstone only work if you add them to `SandBlocks`.

## Requirements

* Java 21 or newer
* Paper, Purpur or a fork of them (tested only on Purpur 1.21.11)
* [ProjectKorra](https://projectkorra.com) 1.12.0 (the version I tested with)
* Optional: [BendingGUI](https://github.com/StrangeOne101/BendingGUI)

## Installation

1. Make sure ProjectKorra is installed and working.
2. Download the jar from the [Releases](https://github.com/aschentar/SandDefense/releases) page.
3. Put it in your server's `plugins/` folder (not `plugins/ProjectKorra/Abilities/`).
4. Restart the server (do not use `/reload`).

When updating, delete the old jar first, then add the new one.

### BendingGUI descriptions (optional)

The addon does not modify BendingGUI files. If you use BendingGUI, add this to `plugins/BendingGUI/language.yml` yourself:

```yaml
Abilities:
  SandArmor: "Encase yourself in sand armor for extra speed and damage resistance."
  SandShield: "Raise a dome of sand that pushes enemies away and stops arrows and enemy bending attacks."
  DustVeil: "Raise a curved wall of dust that slows projectiles and blinds enemies who cross it."
  DuneDrift: "Dash across the sand and surf the dunes."
  Quicksand: "Loosen the sand to slow your enemies and weaken their jumps."
  SandGrip: "Grab an enemy with a hand of sand and pull them closer."
  SandStep: "Crumble into sand and reappear elsewhere on the same stretch of sand."
```

Then reload BendingGUI with `/gui reload`, in game or from the console.

## Known issues

* SandShield stops other abilities through ProjectKorra's collision system. Abilities from other addons that do not register collisions may pass through it.
* The shield is tested on Purpur 1.21.11 with ProjectKorra 1.12.0 only.

If you find a problem, please report it in [Issues](https://github.com/aschentar/SandDefense/issues).

## Building from source

Build with JDK 25 (the jar is compiled with `--release 21`, so it still runs on Java 21+ servers). In IntelliJ IDEA set the Gradle JVM to JDK 25.

```bash
git clone https://github.com/aschentar/SandDefense.git
cd SandDefense
./gradlew clean build
```

The jar will be in `build/libs/`.

## Credits

**DuneDrift** is based on the original ability by [Wehilante](https://projectkorra.com/forum/members/wehilante.51905/), published by him as a public addon and used here with his permission. I modified it: changed the movement code, added the collapsing-sand particles, and adjusted speeds, cooldowns and the way surfing stops.

## License

Copyright (C) 2026 aschentar. Released under the GNU Lesser General Public License v2.1, see [LICENSE](LICENSE).
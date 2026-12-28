# Isle of Berk GeckoLib Fixes

A tiny Forge 1.18.2 compatibility companion that ports
[GeckoLib-Refined](https://github.com/Vonix-Network)'s production
`boneSnapshot` null-snapshot guard onto original GeckoLib `3.0.57` through a
Mixin.

`v1.0.0` is a stable release. It does **not** replace GeckoLib, does **not**
replace Isle of Berk, and does **not** replace Isle of Berk Deadlock Fix.

> Isle of Berk itself is officially discontinued. This companion is for
> clients still running the final `isleofberk-1.2.0` jar with original
> `geckolib-forge-1.18-3.0.57` on Minecraft 1.18.2.

## What this does

GeckoLib 3.0.57 `AnimationController.process` can dereference a missing
`boneSnapshot` during an animation transition. Upstream guarded that with
`assert boneSnapshot != null`, which is compiled out of production JVMs
(assertions disabled). The next field read then crashes the **client render
path**:

```
java.lang.NullPointerException: Cannot read field "rotationValueX"
  because "boneSnapshot" is null
  at software.bernie.geckolib3.core.controller.AnimationController.process(AnimationController.java:479)
```

GeckoLib only fills `AnimationController.boneSnapshots` on the *first* frame of
a transition (`saveSnapshotsForAnimation`). Every later frame runs the same
transition loop without re-saving. If the animation or model resource changes
mid-transition - for example an IoB Variant Loader cache reset (rename, variant
change, baby growth) or a resource reload swapping in a same-named animation
with a different bone set - the extra bone has no snapshot and line 479 throws.
The Oculus shadow pass is simply the first render pass in the frame, which is
why shader users see it there.

This companion repairs the missing entry in original GeckoLib 3.0.57 without
forking GeckoLib:

1. Target
   `software.bernie.geckolib3.core.controller.AnimationController.process`
   with the exact 3.0.57 descriptor.
2. Inject immediately before `setAnimTime(parser, 0.0)`, the first statement of
   the `if (currentAnimation != null)` block that owns the transition loop. In
   3.0.57 this is after every write to `currentAnimation` in the invocation
   (name refresh and `animationQueue.poll()`) and after
   `saveSnapshotsForAnimation` when that ran. One hook covers transition-start
   frames, ongoing-transition frames, and every render pass.
3. For each bone on the current animation whose snapshot is still missing,
   reuse GeckoLib's collection snapshot when available; otherwise construct a
   fresh snapshot from the matched live bone before the loop reads
   `rotationValueX` / position / scale.

The prototype's temporary `Class.forName` probe, Deadlock Fix mixins, and
Variant Loader mixins are **not** part of this product.

## Side / install contract

| Side | Required? | Why |
|---|---|---|
| **Physical client** (including singleplayer and LAN hosts) | **Yes** | `GeoEntityRenderer` calls `AnimationController.process` while rendering Isle of Berk dragons. The NPE is a client crash. |
| **Dedicated server** | **Optional** | Dedicated servers do not run the GeckoLib entity renderer. Installing this companion on the server does not fix a client that is missing it. |

`mods.toml` uses `displayTest="IGNORE_ALL_VERSION"` so a client with this
companion can join a server that does not have it, and a server that does have
it will not reject a client that does not. The Mixin is registered in the
common `mixins` list (not `client` only) because `AnimationController` is a
GeckoLib core class present on both physical sides; that does **not** make
dedicated-server installation mandatory.

**Both-sides installation is not required.** Put the jar on every client that
renders Isle of Berk entities. Server install is extra, not a substitute.

## Exact tested versions

| Component | Tested version | Declared range |
|---|---|---|
| Minecraft | 1.18.2 | `[1.18.2,1.19)` |
| Forge | 40.3.12 | `[40,41)` |
| Java | 17 | toolchain 17 |
| GeckoLib | `geckolib-forge-1.18-3.0.57` (original, not Refined) | `[3.0.57,3.0.58)` |
| Isle of Berk | `isleofberk-1.2.0` | `[1.2.0,1.3)` |

The Mixin is bytecode-specific to GeckoLib 3.0.57 `process`. This release
does **not** claim GeckoLib 3.0.x, 3.1, Fabric, Quilt, or later Minecraft
versions. It is **not** tested with GeckoLib-Refined (Refined already contains
the in-tree guard). Do not install this companion as a general GeckoLib
compatibility pack.

This companion is **independent of** Isle of Berk Deadlock Fix and IoB Variant
Loader. Keep Deadlock Fix if you still need the worldgen / follow-goal guards.
This jar does not provide them.

## Installation

1. Build or obtain `isleofberk-geckolib-fixes-1.0.0.jar`.
2. Keep original `geckolib-forge-1.18-3.0.57.jar` and `isleofberk-1.2.0.jar`
   installed. Do **not** remove them.
3. Drop this companion into the **client** `mods/` folder. Repeat for every
   player client. Dedicated-server `mods/` is optional.
4. Restart the client.

Expected constructor log line:

```
[network.vonix.isleofberkgeckolibfixes.IsleOfBerkGeckoLibFixes/]:
  [IoB-GeckoLibFixes] AnimationController.process boneSnapshot guard loaded
  (v1.0.0). This companion does not replace GeckoLib or Isle of Berk.
```

Expected Mixin apply line in client `logs/debug.log` once GeckoLib loads
`AnimationController` (entity render):

```
Mixing AnimationControllerProcessMixin from isleofberkgeckolibfixes.mixins.json
into software.bernie.geckolib3.core.controller.AnimationController
```

## Removal / rollback

1. Stop the client (and the dedicated server if you installed it there).
2. Delete `isleofberk-geckolib-fixes-1.0.0.jar` from `mods/`.
3. Leave GeckoLib 3.0.57 and Isle of Berk 1.2.0 in place.
4. Restart.

No world data, config files, or other mods are rewritten by this companion.
Removing the jar returns GeckoLib to its original `assert`-only behaviour.

## Building

Requires JDK 17 and internet access for ForgeGradle's first resolution.

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
./gradlew clean build --no-daemon
# Output: build/libs/isleofberk-geckolib-fixes-1.0.0.jar
```

`libs/` is for local compile-only / run-only dependency JARs. It is gitignored
and must never be committed or packaged.

`build` also runs `scripts/verify-candidate.py`, which checks the Mixin JSON,
mods.toml, manifest, refmap, and archive inventory.

## Validation

- Java 17 ForgeGradle compile and reobfuscation of this companion.
- Packaged-JAR metadata / Mixin / refmap / forbidden-scope inspection.
- Deterministic reproduction of the exact line-479 NPE against unmodified
  GeckoLib 3.0.57 (`Repro.java`).
- Real Forge 40.3.12 + GeckoLib 3.0.57 dedicated-server A/B harness: crashes
  with the exact NPE without this jar; completes with `1.0.0` loaded, and
  `debug.log` shows the Mixin applied to `AnimationController`.

Not exercised here: a physical client render with Oculus shaders and the exact
reported modpack.

See [docs/ROOT-CAUSE.md](docs/ROOT-CAUSE.md), [docs/EVIDENCE.md](docs/EVIDENCE.md),
[docs/VALIDATION.md](docs/VALIDATION.md), and
[docs/REMAPPING.md](docs/REMAPPING.md).

## Credits

- GeckoLib by Gecko, Eliot, AzureDoom, Chappie, DerToaster (MIT).
- Isle of Berk by the GACMD team (Ghanou Craft, Apprentice Necromancer,
  TooTHleZZ & Arsian).
- In-tree `boneSnapshot` lazy-init behaviour from GeckoLib-Refined
  `1.18.2-3.0.57+refined.1` (`[OPTIMIZED]` `AnimationController.process`
  guard).
- Companion authored by Vonix Network.

## License

MIT — see [LICENSE](LICENSE).

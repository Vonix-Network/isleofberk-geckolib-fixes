# Validation for v1.0.0

`v1.0.0` moves the snapshot repair to the pre-transition-loop hook described
in [ROOT-CAUSE.md](ROOT-CAUSE.md). Evidence is recorded in
[EVIDENCE.md](EVIDENCE.md).

## Deterministic checks (always part of `./gradlew build`)

`scripts/verify-candidate.py` is wired into Gradle `check`.

Source phase:

- Package namespace is `network.vonix.isleofberkgeckolibfixes`.
- Deadlock Fix identifiers are absent (`isleofberkdeadlockfix`,
  `ADragonBaseMixin`, `AltFollowGoalMixin`, `Worker-Main`, `isWaterBelow`).
- Variant Loader identifiers are absent (`iobvariantloader`,
  `AltFollowGoal`).
- Temporary feasibility probe `Class.forName` is absent.
- Mixin source contains the exact `process` descriptor and the
  `setAnimTime(MolangParser, double)` INVOKE target that marks the start of the
  transition loop; a source that only hooks `saveSnapshotsForAnimation` fails.

Artifact phase (reobfuscated primary JAR):

- File name is `isleofberk-geckolib-fixes-1.0.0.jar`.
- Required entries listed in `src/test/fixtures/required-archive-entries.txt`
  are present.
- Forbidden archive prefixes listed in
  `src/test/fixtures/forbidden-archive-prefixes.txt` are absent (no bundled
  GeckoLib, Isle of Berk, Variant Loader, or Deadlock Fix classes).
- `META-INF/mods.toml` has `modId="isleofberkgeckolibfixes"`, version
  `1.0.0`, GeckoLib range `[3.0.57,3.0.58)`, no `iobvariantloader`
  dependency, and `displayTest="IGNORE_ALL_VERSION"`.
- Manifest `MixinConfigs` equals `isleofberkgeckolibfixes.mixins.json`.
- Mixin JSON lists only `AnimationControllerProcessMixin` and points at
  `isleofberkgeckolibfixes.refmap.json`.
- Refmap file exists. Empty `mappings`/`data` is accepted for this
  `remap = false` GeckoLib hook; a missing file is not.

## Runtime proof performed for 1.0.0

1. Raw GeckoLib 3.0.57 harness (`Repro.java`, no Mixin): two-tick scenario where
   tick 1 starts a transition with bone set `[root]` and tick 2 resolves the
   same animation name with bone set `[root, extra]`. Produces the exact report:
   `NullPointerException: Cannot read field "rotationValueX" because "boneSnapshot" is null`
   at `AnimationController.java:479`, caller `AnimationProcessor.tickAnimation(AnimationProcessor.java:69)`.
2. Forge 40.3.12 dedicated-server harness (throwaway mod `geckoharness`,
   GeckoLib 3.0.57 + Isle of Berk 1.2.0) running the same scenario:
   - without `isleofberk-geckolib-fixes-1.0.0.jar`: same NPE, same line 479;
   - with it: `TICK1_OK state=Transitioning currentBones=1 TICK2_NO_CRASH`,
     and `debug.log` shows
     `Mixing AnimationControllerProcessMixin from isleofberkgeckolibfixes.mixins.json into software.bernie.geckolib3.core.controller.AnimationController`.

## Not claimed by this release

- A physical Minecraft client render-path run with Oculus shaders, the exact
  reported modpack (Dragon_Classes, AstraLex, Etc.), and the exact entity
  ("Scauldron") was not performed in this environment (no display session).
- GeckoLib versions other than original `3.0.57`.
- Multiplayer proxy paths.

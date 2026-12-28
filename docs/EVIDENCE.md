# Evidence — 1.0.0

Release artifact: `isleofberk-geckolib-fixes-1.0.0.jar`
sha256 `75bcae3d45ecd359b3c04907bc7ec30550efd83420d8c1c900fbcba79ff1416d`.

## 1. Source and artifact gates

```
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
./gradlew clean build --no-daemon
```

Passes `verifyCandidateSources` (process descriptor + `setAnimTime` pre-loop
target + forbidden-scope scan) and `verifyCandidatePackaging`
(`isleofberk-geckolib-fixes-1.0.0.jar`, 12 entries, manifest MixinConfigs,
mods.toml version, refmap, class namespace).

## 2. Raw GeckoLib 3.0.57 harness (no Mixin) — crash proof

Harness: scratch `gecko-repro/Repro.java` (same two-tick scenario described in
`ROOT-CAUSE.md`), compiled against the unmodified
`geckolib-forge-1.18-3.0.57.jar` + fastutil + commons-lang3 + gson.
Result:

```
TICK1_OK state=Transitioning currentBones=1
TICK2_CRASH=java.lang.NullPointerException: Cannot read field "rotationValueX" because "boneSnapshot" is null
  at software.bernie.geckolib3.core.controller.AnimationController.process(AnimationController.java:479)
  at software.bernie.geckolib3.core.processor.AnimationProcessor.tickAnimation(AnimationProcessor.java:69)
```

## 3. Forge 40.3.12 dedicated-server A/B (real Mixin)

Harness mod `geckoharness` (scratch `gecko-harness/`): GeckoLib 3.0.57 +
Isle of Berk 1.2.0, drives `AnimationProcessor.tickAnimation` twice with the
same scenario on server start, writes `harness-result.txt`.

Run A — no `isleofberk-geckolib-fixes` jar:

```
[GECKO-HARNESS] FAIL java.lang.NullPointerException: Cannot read field "rotationValueX" because "boneSnapshot" is null
  at TRANSFORMER/geckolib3@3.0.57/software.bernie.geckolib3.core.controller.AnimationController.process(AnimationController.java:479)
  at TRANSFORMER/geckolib3@3.0.57/software.bernie.geckolib3.core.processor.AnimationProcessor.tickAnimation(AnimationProcessor.java:69)
```

Run B — same harness with `isleofberk-geckolib-fixes-1.0.0.jar` on the runtime:

```
[GECKO-HARNESS] OUTCOME TICK1_OK state=Transitioning currentBones=1 TICK2_NO_CRASH
```

`run/logs/debug.log` for run B:

```
Registering mixin config: isleofberkgeckolibfixes.mixins.json
Preparing isleofberkgeckolibfixes.mixins.json (1)
Mixing AnimationControllerProcessMixin from isleofberkgeckolibfixes.mixins.json into software.bernie.geckolib3.core.controller.AnimationController
```

The two runs differ only by the presence of the release jar. Full logs are kept
in the build scratch under `gecko-harness/{run-nofix2.log,run-withfix.log}` and
`gecko-harness/run/logs/debug.log`.

## 4. Not yet evidenced

- A physical Minecraft client render of a Skrill with Oculus shaders and the
  exact reported modpack (no display-attached client run was performed here).
- Dedicated-server boot of the 1.0.0 jar with Isle of Berk 1.2.0 summoning a
  Skrill (`scripts/run-packaged-server-gate.py` still expects its own prepared
  runtime path).

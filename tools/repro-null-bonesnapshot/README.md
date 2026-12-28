# Deterministic repro — AnimationController.process boneSnapshot NPE

Compiles a standalone `Repro.java` against the unmodified
`geckolib-forge-1.18-3.0.57.jar` and drives the real
`AnimationProcessor.tickAnimation` -> `AnimationController.process` path:

- Tick 1 starts a 10-tick transition for `anim1` with bone set `[root]`.
- Tick 2 resolves `anim1` to a same-named animation with bone set
  `[root, extra]`, so GeckoLib skips `saveSnapshotsForAnimation` and
  `boneSnapshots.get("extra")` is null at `AnimationController.process:479`.

Run:

```bash
mkdir -p libs out
cp /path/to/geckolib-forge-1.18-3.0.57.jar libs/
unzip -oq libs/geckolib-forge-1.18-3.0.57.jar -x '*.java' -d gl   # jar embeds sources; compile classes only
# fastutil, commons-lang3 and gson can be resolved from any Forge 1.18.2/Gradle cache
javac -cp "gl:<fastutil.jar>:<commons-lang3.jar>:<gson.jar>" -d out Repro.java
java -cp "out:gl:<fastutil.jar>:<commons-lang3.jar>:<gson.jar>" Repro
```

Without the companion jar the expected output is:

```
TICK1_OK state=Transitioning currentBones=1
TICK2_CRASH=java.lang.NullPointerException: Cannot read field "rotationValueX" because "boneSnapshot" is null
  at software.bernie.geckolib3.core.controller.AnimationController.process(AnimationController.java:479)
  at software.bernie.geckolib3.core.processor.AnimationProcessor.tickAnimation(AnimationProcessor.java:69)
```

A Forge dedicated-server A/B harness that runs the same scenario with the
packaged companion jar shows `TICK2_NO_CRASH` and the Mixin apply line in
`debug.log`; see `docs/EVIDENCE.md`.

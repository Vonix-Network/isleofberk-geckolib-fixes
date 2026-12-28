# Root cause — GeckoLib 3.0.57 `boneSnapshot` NPE (crash line 479)

Crash signature:

```
java.lang.NullPointerException: Cannot read field "rotationValueX" because "boneSnapshot" is null
  at software.bernie.geckolib3.core.controller.AnimationController.process(AnimationController.java:479)
  at software.bernie.geckolib3.core.processor.AnimationProcessor.tickAnimation(AnimationProcessor.java:69)
```

## What line 479 actually is

In the unmodified `geckolib-forge-1.18-3.0.57.jar` LineNumberTable, line 479 is
bytecode offset 672 of `AnimationController.process`: the first read of the
local `boneSnapshot` when building the transition `AnimationPoint` for
`boneAnimationQueue.rotationXQueue()` (`boneSnapshot.rotationValueX`). The
upstream `assert boneSnapshot != null` sits a few lines earlier and is compiled
out on production JVMs, so the read dereferences `null`.

`boneSnapshot` comes from:

```java
BoneSnapshot boneSnapshot = (BoneSnapshot) this.boneSnapshots.get(boneAnimation.boneName);
```

inside the `AnimationState.Transitioning` branch's
`if (this.currentAnimation != null)` loop.

## Why the map entry can be missing

`this.boneSnapshots` is only filled by `saveSnapshotsForAnimation(...)`, and
that call is inside:

```java
if (adjustedTick == 0.0 || this.isJustStarting) {
    ...
    this.currentAnimation = (Animation) this.animationQueue.poll();
    this.resetEventKeyFrames();
    this.saveSnapshotsForAnimation(this.currentAnimation, boneSnapshotCollection);
}
```

That block runs only on the **first** frame of a transition. Every later frame
of the same transition still executes the bone loop (the `if (this.currentAnimation != null)`
block starts at bytecode offset 371, *after* the `adjustedTick == 0.0` block),
without re-running `saveSnapshotsForAnimation`.

Two things can then make the loop look up a bone that was never saved:

1. **Animation resource changed mid-transition.** At the top of every
   `process()` call (offset 183-193 in source terms), if `currentAnimation != null`
   it calls `model.getAnimation(currentAnimation.animationName, animatable)` and
   replaces `currentAnimation` with the result. If the animation file for that
   entity resolves to a new object (resource reload / IoB Variant Loader cache
   reset / named variant / baby-adult variant switch) whose bone list differs
   from the one that was active when the transition started, the extra bones
   have no controller snapshot.
2. **Model bone list changed mid-transition.** `GeoEntityRenderer.render` calls
   `modelProvider.getModel(getModelLocation(animatable))` before
   `setLivingAnimations`. When the location changes, `AnimatedGeoModel.getModel`
   clears and rebuilds `modelRendererList`; `updateBoneSnapshots` adds the new
   bones to the per-entity collection, but `AnimationController.boneSnapshots`
   still only holds the transition-start set.

The Oculus shadow pass is **not** a separate bug path. With shaders enabled the
shadow pass is simply the first pass in the frame that renders entities, so it
is the first to call `tickAnimation` -> `process` on the frame where the
mismatch exists. The same NPE happens in the main render pass when shaders are
off (see upstream GeckoLib issue #817).

## Why the 1.0.0 hook placement is the complete one

The repair injection is placed at the `INVOKE` of `AnimationController.setAnimTime(MolangParser, double)`
with `shift = BEFORE`, inside `process`'s `if (currentAnimation != null)` block.

In GeckoLib 3.0.57 bytecode:

- `375: ifnonnull` — null check on `currentAnimation` (injection only runs when non-null)
- `382: invokevirtual setAnimTime` — injection lands immediately before this
- `385-392` — iterate `currentAnimation.boneAnimations`
- `439-447` — `boneSnapshots.get(boneName)` (the only read of the field in `process`)
- `690` — line 479 `rotationValueX` read

At offset 382 every write to `currentAnimation` in this invocation has already
happened (the name refresh at the top of `process` and the `animationQueue.poll()`
at transition start) and `saveSnapshotsForAnimation` has already run if this is
the first transition frame. Therefore one hook covers:

- transition-start frames where `saveSnapshotsForAnimation` left a bone out,
- ongoing-transition frames where `saveSnapshotsForAnimation` was skipped,
- animation-name refreshes that swap in a different-bone animation object,
- any render pass (shadow pass, main pass, layer render) that reaches `process` first.

For each bone in `currentAnimation.boneAnimations` whose controller snapshot is
missing, the repair copies the collection's snapshot for that bone when present
and otherwise constructs `new BoneSnapshot(matchedLiveBone)`. It never replaces
an existing snapshot.

## Deterministic reproduction

`tools/repro-null-bonesnapshot/Repro.java` drives the real GeckoLib
3.0.57 `AnimationProcessor.tickAnimation` -> `AnimationController.process` with
two fake bones (`root`, `extra`):

1. Tick 1: `setAnimation("anim1")` starts a 10-tick transition for an animation
   with only `root`; `saveSnapshotsForAnimation` caches `root` only.
2. Between ticks the model resolves `"anim1"` to a same-named animation whose
   bone list is `root` + `extra` (the resource-swap case).
3. Tick 2: ongoing transition (`adjustedTick = 1.0`, `isJustStarting = false`),
   so `saveSnapshotsForAnimation` is skipped and `boneSnapshots.get("extra")` is
   null at line 479.

Without the companion jar this throws exactly:

```
java.lang.NullPointerException: Cannot read field "rotationValueX" because "boneSnapshot" is null
  at software.bernie.geckolib3.core.controller.AnimationController.process(AnimationController.java:479)
  at software.bernie.geckolib3.core.processor.AnimationProcessor.tickAnimation(AnimationProcessor.java:69)
```

The same harness packaged as a throwaway Forge 40.3.12 dedicated-server mod and
run against unmodified GeckoLib 3.0.57 produced the same crash; adding
`isleofberk-geckolib-fixes-1.0.0.jar` to the same run produced
`TICK1_OK state=Transitioning currentBones=1 TICK2_NO_CRASH` and the Mixin log
line `Mixing AnimationControllerProcessMixin from isleofberkgeckolibfixes.mixins.json into software.bernie.geckolib3.core.controller.AnimationController`.

## In-game reproduction (client)

The crash requires a live animation transition whose animation/model resource
changes before the transition finishes.

1. Client: Minecraft 1.18.2, Forge 40.3.12, `geckolib-forge-1.18-3.0.57`,
   `isleofberk-1.2.0`, IoB Variant Loader `2.7.0`
   (`iobvariantloader-2.7.0-all.jar`), Oculus `1.6.4` with a shader pack
   (e.g. AstraLex) enabled. Do **not** install `isleofberk-geckolib-fixes`.
2. Be in a world with a Skrill (or any Isle of Berk dragon) rendered on screen
   while it transitions between animations (e.g. idle -> flying/takeoff or an
   attack animation; any transition with `transitionLengthTicks > 0`).
3. During that transition, make IoB Variant Loader reset the dragon's
   model/animation cache:
   - rename the dragon (name tag / anvil name) to a name that resolves to a
     variant/custom model or animation in your resource packs, **or**
   - change its variant or let a baby grow up (`onSyncedDataUpdated` for
     `CUSTOM_NAME` / `VARIANT_NAME` / `DATA_BABY_ID` calls `resetCache()`), **or**
   - press `F3+T` (resource reload). The resource pack list in the report
     includes `Dragon_Classes_v1.2.zip`, which supplies variant/custom
     model + animation resources.
4. The first frame that renders the dragon after the cache reset resolves a
   same-named animation/model with a different bone set. With shaders on the
   crash is reported in `ShadowRenderer.renderEntities` (shadow pass renders
   entities before the main pass); without shaders it is reported in
   `LevelRenderer.renderLevel`. Either way the top frame is
   `AnimationController.process(AnimationController.java:479)`.

Because the trigger is a race between a transition in flight and the cache
reset, it is intermittent in normal play; the harness above removes the race
and reproduces it deterministically.

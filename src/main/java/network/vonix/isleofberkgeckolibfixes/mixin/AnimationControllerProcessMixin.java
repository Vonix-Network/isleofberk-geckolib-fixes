package network.vonix.isleofberkgeckolibfixes.mixin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.builder.Animation;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.keyframe.BoneAnimation;
import software.bernie.geckolib3.core.molang.MolangParser;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.core.snapshot.BoneSnapshot;

/**
 * Ports GeckoLib-Refined's production {@code boneSnapshot} null guard into
 * original GeckoLib 3.0.57 without forking GeckoLib.
 *
 * <p>Upstream {@code AnimationController.process} relies on
 * {@code assert boneSnapshot != null}, which is a no-op on production JVMs.
 * The transition loop reads {@code this.boneSnapshots.get(boneAnimation.boneName)}
 * and immediately dereferences the result ({@code rotationValueX} and
 * siblings). GeckoLib 3.0.57 only populates that map when a transition starts
 * ({@code adjustedTick == 0.0 || isJustStarting}); on every later frame of the
 * transition the same loop runs without re-saving snapshots.</p>
 *
 * <p>The crash therefore happens on an <em>ongoing</em> transition when
 * {@code currentAnimation} no longer matches the snapshot set that was saved
 * at transition start - either because {@code getAnimation(...)} at the top of
 * {@code process} resolved a same-named animation with a different bone list
 * (animation resource changed under Variant Loader / resource reload) or
 * because the model's bone list changed under the transition. A render pass
 * that happens to be the first one in the frame (Oculus shadow pass) simply
 * reaches this code first; it is not a separate code path.</p>
 *
 * <p>The injection sits immediately before {@code setAnimTime(parser, 0.0)},
 * which in GeckoLib 3.0.57 is the first statement of the
 * {@code if (currentAnimation != null)} block that owns the transition loop.
 * At that bytecode location all writes to {@code currentAnimation} in this
 * invocation have already happened (the animation-name refresh at the top of
 * {@code process}, and the {@code animationQueue.poll()} at transition start)
 * and {@code saveSnapshotsForAnimation} has already run for that invocation.
 * Missing entries are seeded from GeckoLib's collection snapshot when present,
 * otherwise from the matched live bone. The original loop then always reads a
 * non-null value.</p>
 *
 * <p>Optional/pseudo targets are not used: GeckoLib 3.0.57's private
 * {@code setAnimTime(MolangParser, double)} is on the compile classpath, so
 * Mixin AP must fail the build if the hook disappears.</p>
 */
@Mixin(value = AnimationController.class, remap = false)
public abstract class AnimationControllerProcessMixin<T extends IAnimatable> {
    @Shadow(remap = false)
    @Final
    private HashMap<String, BoneSnapshot> boneSnapshots;

    @Shadow(remap = false)
    protected Animation currentAnimation;

    @Inject(
            method = "process(DLsoftware/bernie/geckolib3/core/event/predicate/AnimationEvent;Ljava/util/List;Ljava/util/Map;Lsoftware/bernie/geckolib3/core/molang/MolangParser;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lsoftware/bernie/geckolib3/core/controller/AnimationController;setAnimTime(Lsoftware/bernie/geckolib3/core/molang/MolangParser;D)V",
                    shift = At.Shift.BEFORE),
            require = 1,
            remap = false)
    private void vonix$seedMissingBoneSnapshotsBeforeTransitionLoop(
            double tick,
            AnimationEvent<T> event,
            List<IBone> modelRendererList,
            Map<String, Pair<IBone, BoneSnapshot>> boneSnapshotCollection,
            MolangParser parser,
            boolean crashWhenCantFindBone,
            CallbackInfo ci) {
        vonix$repairMissingBoneSnapshots(currentAnimation, modelRendererList, boneSnapshotCollection);
    }

    @Unique
    private void vonix$repairMissingBoneSnapshots(
            Animation animation,
            List<IBone> modelRendererList,
            Map<String, Pair<IBone, BoneSnapshot>> boneSnapshotCollection) {
        if (animation == null || animation.boneAnimations == null || boneSnapshots == null
                || modelRendererList == null) {
            return;
        }

        for (BoneAnimation boneAnimation : animation.boneAnimations) {
            if (boneAnimation == null || boneAnimation.boneName == null) {
                continue;
            }
            if (boneSnapshots.get(boneAnimation.boneName) != null) {
                continue;
            }

            BoneSnapshot fallback = null;
            if (boneSnapshotCollection != null) {
                Pair<IBone, BoneSnapshot> collectionEntry = boneSnapshotCollection.get(boneAnimation.boneName);
                if (collectionEntry != null && collectionEntry.getRight() != null) {
                    fallback = new BoneSnapshot(collectionEntry.getRight());
                }
            }

            if (fallback == null) {
                for (IBone bone : modelRendererList) {
                    if (bone != null && boneAnimation.boneName.equals(bone.getName())) {
                        fallback = new BoneSnapshot(bone);
                        break;
                    }
                }
            }

            if (fallback != null) {
                boneSnapshots.put(boneAnimation.boneName, fallback);
            }
        }
    }
}

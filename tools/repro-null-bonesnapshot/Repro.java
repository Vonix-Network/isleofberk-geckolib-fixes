import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.tuple.Pair;

import software.bernie.geckolib3.core.ConstantValue;
import software.bernie.geckolib3.core.IAnimatable;
import software.bernie.geckolib3.core.IAnimatableModel;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.builder.Animation;
import software.bernie.geckolib3.core.builder.AnimationBuilder;
import software.bernie.geckolib3.core.builder.ILoopType;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.keyframe.BoneAnimation;
import software.bernie.geckolib3.core.keyframe.KeyFrame;
import software.bernie.geckolib3.core.keyframe.VectorKeyFrameList;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;
import software.bernie.geckolib3.core.molang.MolangParser;
import software.bernie.geckolib3.core.processor.AnimationProcessor;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.core.snapshot.BoneSnapshot;
import software.bernie.shadowed.eliotlash.mclib.math.IValue;

/**
 * Deterministic reproduction of the GeckoLib 3.0.57 AnimationController.process
 * boneSnapshot NPE (crash report line 479):
 *
 * Tick 1 starts a transition on animation "anim1" whose bone set is [root].
 * Tick 2 continues that transition after the model resolves "anim1" to an
 * animation object whose bone set is [root, extra] (same name, different
 * animation resource - what a Variant Loader / resource-reload / model swap
 * does mid-transition). GeckoLib skips saveSnapshotsForAnimation on the
 * ongoing-transition frame and dereferences boneSnapshots.get("extra") == null
 * at AnimationController.process:479.
 */
public class Repro {
    static class FakeBone implements IBone {
        final String name;
        float rx, ry, rz, px, py, pz, sx = 1, sy = 1, sz = 1, pvx, pvy, pvz;
        boolean hidden;
        BoneSnapshot initial;

        FakeBone(String name) {
            this.name = name;
        }

        public float getRotationX() { return rx; }
        public float getRotationY() { return ry; }
        public float getRotationZ() { return rz; }
        public float getPositionX() { return px; }
        public float getPositionY() { return py; }
        public float getPositionZ() { return pz; }
        public float getScaleX() { return sx; }
        public float getScaleY() { return sy; }
        public float getScaleZ() { return sz; }
        public void setRotationX(float v) { rx = v; }
        public void setRotationY(float v) { ry = v; }
        public void setRotationZ(float v) { rz = v; }
        public void setPositionX(float v) { px = v; }
        public void setPositionY(float v) { py = v; }
        public void setPositionZ(float v) { pz = v; }
        public void setScaleX(float v) { sx = v; }
        public void setScaleY(float v) { sy = v; }
        public void setScaleZ(float v) { sz = v; }
        public void setPivotX(float v) { pvx = v; }
        public void setPivotY(float v) { pvy = v; }
        public void setPivotZ(float v) { pvz = v; }
        public float getPivotX() { return pvx; }
        public float getPivotY() { return pvy; }
        public float getPivotZ() { return pvz; }
        public boolean isHidden() { return hidden; }
        public boolean cubesAreHidden() { return hidden; }
        public boolean childBonesAreHiddenToo() { return hidden; }
        public void setHidden(boolean v) { hidden = v; }
        public void setCubesHidden(boolean v) {}
        public void setHidden(boolean v, boolean c) { hidden = v; }
        public void setModelRendererName(String n) {}
        public void saveInitialSnapshot() { initial = new BoneSnapshot(this); }
        public BoneSnapshot getInitialSnapshot() { return initial; }
        public String getName() { return name; }
    }

    static class FakeAnimatable implements IAnimatable {
        final AnimationFactory factory = new AnimationFactory(this);
        public void registerControllers(AnimationData data) {}
        public AnimationFactory getFactory() { return factory; }
    }

    static class FakeModel implements IAnimatableModel<FakeAnimatable> {
        AnimationProcessor processor;
        Map<String, Animation> animations = new HashMap<>();
        public AnimationProcessor getAnimationProcessor() { return processor; }
        public Animation getAnimation(String name, IAnimatable animatable) { return animations.get(name); }
        public void setMolangQueries(IAnimatable animatable, double seekTime) {}
    }

    static Animation makeAnimation(String name, String... bones) {
        Animation a = new Animation();
        a.animationName = name;
        a.animationLength = 20.0;
        a.loop = ILoopType.EDefaultLoopTypes.LOOP;
        a.boneAnimations = new ArrayList<>();
        a.soundKeyFrames = new ArrayList<>();
        a.particleKeyFrames = new ArrayList<>();
        a.customInstructionKeyframes = new ArrayList<>();
        for (String bone : bones) {
            a.boneAnimations.add(makeBoneAnimation(bone));
        }
        return a;
    }

    static BoneAnimation makeBoneAnimation(String boneName) {
        BoneAnimation ba = new BoneAnimation(boneName);
        ba.rotationKeyFrames = keyframes();
        ba.positionKeyFrames = emptyKeyframes();
        ba.scaleKeyFrames = emptyKeyframes();
        return ba;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static VectorKeyFrameList keyframes() {
        KeyFrame kf = new KeyFrame(1.0, (IValue) ConstantValue.fromFloat(10f), (IValue) ConstantValue.fromFloat(20f));
        List x = new ArrayList();
        List y = new ArrayList();
        List z = new ArrayList();
        x.add(kf);
        y.add(kf);
        z.add(kf);
        return new VectorKeyFrameList(x, y, z);
    }

    static VectorKeyFrameList emptyKeyframes() {
        return new VectorKeyFrameList(new ArrayList(), new ArrayList(), new ArrayList());
    }

    public static void main(String[] args) {
        FakeAnimatable animatable = new FakeAnimatable();
        FakeModel model = new FakeModel();
        model.processor = new AnimationProcessor(model);
        AnimationProcessor processor = model.processor;

        FakeBone root = new FakeBone("root");
        FakeBone extra = new FakeBone("extra");
        processor.registerModelRenderer(root);
        processor.registerModelRenderer(extra);

        Animation animA = makeAnimation("anim1", "root");
        Animation animB = makeAnimation("anim1", "root", "extra");
        model.animations.put("anim1", animA);
        AnimationController.addModelFetcher(a -> (IAnimatableModel) model);

        AnimationController<FakeAnimatable> controller =
                new AnimationController<>(animatable, "controller", 10.0f,
                        (AnimationController.IAnimationPredicate<FakeAnimatable>) event -> PlayState.CONTINUE);
        AnimationData data = animatable.factory.getOrCreateAnimationData(1);
        data.addAnimationController(controller);
        controller.setAnimation(new AnimationBuilder().addAnimation("anim1", ILoopType.EDefaultLoopTypes.LOOP));

        MolangParser parser = new MolangParser();
        AnimationEvent<FakeAnimatable> event = new AnimationEvent<>(animatable, 0f, 0f, 0f, false, new ArrayList<>());
        event.setController(controller);

        // Frame 1: transition starts; saveSnapshotsForAnimation caches "root" only.
        processor.tickAnimation(animatable, 1, 2.0, event, parser, false);
        System.out.println("TICK1_OK state=" + controller.getAnimationState()
                + " currentBones=" + controller.getCurrentAnimation().boneAnimations.size());

        // Animation resource resolves to a same-named animation with an extra bone
        // (mid-transition animation/model swap).
        model.animations.put("anim1", animB);

        // Frame 2: ongoing transition, adjustedTick != 0, saveSnapshots skipped.
        try {
            processor.tickAnimation(animatable, 1, 3.0, event, parser, false);
            System.out.println("TICK2_NO_CRASH");
        } catch (Throwable t) {
            System.out.println("TICK2_CRASH=" + t.getClass().getName() + ": " + t.getMessage());
            for (StackTraceElement el : t.getStackTrace()) {
                if (el.getClassName().contains("AnimationController") || el.getClassName().contains("AnimationProcessor")) {
                    System.out.println("  at " + el);
                }
            }
            if (!(t instanceof NullPointerException)
                    || !String.valueOf(t.getMessage()).contains("boneSnapshot")
                    || !String.valueOf(t.getMessage()).contains("rotationValueX")) {
                System.exit(2);
            }
            System.exit(0);
        }
    }
}

# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

`v1.0.0` is the first stable release. It does not replace GeckoLib, Isle of
Berk, or Isle of Berk Deadlock Fix.

## [Unreleased]

## [1.0.0] - 2026-12-27

### Fixed
- Repair missing `AnimationController.boneSnapshots` entries immediately before
  the transition loop (at the `setAnimTime(MolangParser, double)` INVOKE in
  `AnimationController.process`), instead of at `process` entry and after
  `saveSnapshotsForAnimation`.
- This closes the actual crash path for
  `AnimationController.process(AnimationController.java:479)` (GeckoLib 3.0.57):
  GeckoLib calls `saveSnapshotsForAnimation` only on the first frame of a
  transition. On every later frame it skips that call, and it may have already
  replaced `currentAnimation` at the top of `process` with a same-named
  animation whose bone list changed (IoB Variant Loader cache reset during a
  transition, resource reload, or model bone-list rebuild). The previous
  `process` HEAD hook ran before that replacement and the post-save hook was
  skipped on ongoing transitions, so the extra bone still produced a null
  `boneSnapshot` and the `rotationValueX` NPE.
- Snapshot repair now runs after every `currentAnimation` write in the
  invocation (name refresh and transition-start poll) and after
  `saveSnapshotsForAnimation`, so one hook covers transition-start frames,
  ongoing-transition frames, and every render pass (including the Oculus shadow
  pass, which merely reaches the code first when shaders are enabled).
- Missing entries still prefer GeckoLib's collection snapshot and otherwise
  construct a snapshot from the matched live bone; existing snapshots are never
  overwritten.

### Changed
- Version promoted from `1.0.0-rc1` / `0.1.0-beta.3` to `1.0.0` (first
  non-prerelease; there was no stable 1.0.0 before).
- Added `docs/ROOT-CAUSE.md` and `docs/EVIDENCE.md` with the bytecode
  analysis, deterministic reproduction, and A/B proof.

### Verification
- `Repro.java` against unmodified `geckolib-forge-1.18-3.0.57.jar` reproduces
  the exact NPE message and stack frames
  (`AnimationController.java:479` <- `AnimationProcessor.java:69`).
- Throwaway Forge 40.3.12 dedicated-server harness running real GeckoLib 3.0.57
  `AnimationProcessor.tickAnimation`: fails with the same NPE without this jar;
  with `isleofberk-geckolib-fixes-1.0.0.jar` it completes
  (`TICK1_OK ... TICK2_NO_CRASH`) and logs
  `Mixing AnimationControllerProcessMixin ... into software.bernie.geckolib3.core.controller.AnimationController`.
- A physical Minecraft client render with Oculus shaders / the exact modpack was
  not available in this environment.

## [0.1.0-beta.3] - 2026-08-26

### Fixed
- Repair missing controller snapshots at `AnimationController.process` entry,
  not only after `saveSnapshotsForAnimation`.
- Prefer GeckoLib's existing collection snapshot and fall back to a snapshot
  constructed from the matched live bone.

### Compatibility
- Scoped to Minecraft `1.18.2`, Forge `40.3.12`, original GeckoLib
  `3.0.57`, and Isle of Berk `1.2.0`.
- Designed to coexist with IoB Variant Loader and Isle of Berk Performance
  Patches without bundling or replacing either project.

### Verification
- Independent exact-pin review passed for the targeted
  `boneSnapshot.rotationValueX` failure and packaged artifact.
- Build, archive, metadata, Mixin, refmap, and packaged dedicated-server
  gates passed.
- A physical client render-path test was not available; this beta must not be
  treated as a production-confirmed crash fix.

### Installation
- Install this JAR on each client that renders Isle of Berk entities.
- Keep original GeckoLib `3.0.57` and Isle of Berk `1.2.0` installed.
- Dedicated-server installation is optional and does not substitute for the
  client installation.

## [0.1.0-beta.2] - 2026-08-26

### Fixed
- Seed missing transition snapshots with `IBone.saveSnapshot()` instead of
  skipping the repair when `IBone.getInitialSnapshot()` is null. This covers
  the residual failure shown by the `UDivjgc` crash report.

## [0.1.0-beta.1] - 2026-08-22

### Added
- Standalone Forge 1.18.2 companion `isleofberkgeckolibfixes` that ports
  GeckoLib-Refined's `AnimationController.process` `boneSnapshot` null-snapshot
  guard through a Mixin.
- Exact-descriptor inject into
  `software.bernie.geckolib3.core.controller.AnimationController.process` after
  `saveSnapshotsForAnimation`, seeding a missing snapshot from the matched
  bone before the original transition loop dereferences it.
- Narrow GeckoLib dependency range `[3.0.57,3.0.58)` and Isle of Berk range
  `[1.2.0,1.3)`, tested against Forge `1.18.2-40.3.12` / Java 17.
- Client-required, dedicated-server-optional install contract with
  `displayTest="IGNORE_ALL_VERSION"`.
- Deterministic source and packaged-JAR checks that require the Mixin
  config/refmap/manifest relationship and reject Deadlock Fix, Variant Loader,
  and bundled upstream JARs.

### Scope explicitly not included
- No `ADragonBaseMixin`, worldgen deadlock guard, or Variant Loader follow-goal
  code.
- No GeckoLib or Isle of Berk classes, resources, or JARs inside the artifact.
- No performance tuning and no claim of broad GeckoLib 3.0.x compatibility.

[Unreleased]: https://github.com/Vonix-Network/isleofberk-geckolib-fixes/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/Vonix-Network/isleofberk-geckolib-fixes/releases/tag/v1.0.0
[0.1.0-beta.3]: https://github.com/Vonix-Network/isleofberk-geckolib-fixes/releases/tag/v0.1.0-beta.3
[0.1.0-beta.1]: https://github.com/Vonix-Network/isleofberk-geckolib-fixes/releases/tag/v0.1.0-beta.1

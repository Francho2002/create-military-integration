# CMI 0.2.0 — Cycle 00.1 reproducibility

## Scope and exact source

- Commit tested: `a4c37aa4b0a0af902ac3223cf23d6d7550df59ab`.
- Source was extracted from that Git commit with `git archive`; the build ran in a new temporary directory, not in the dirty developer checkout.
- Temporary source path: `C:\Users\panch\AppData\Local\Temp\cmi-cycle00.1-clean-5cf6537b8b744b3fbb15775fcde70848\source`.
- Branch: `develop/cmi-0.2.0`. The branch HEAD remained the tested commit during this validation.
- Environment: OpenJDK 21.0.11, Gradle 9.2.1, Windows PowerShell 7.6.
- No Minecraft instance, client, or server was started. CMI was not installed.

The committed `build.gradle` registers **17** regression entry points, and committed `dependency-hashes.properties` contains **11** pinned entries. The earlier Cycle 00 report counted extra tests and a dependency pin from the pre-existing dirty working tree; those counts did not describe commit `a4c37aa` and are superseded by this report.

## Candidate inputs and classpath

The candidate inputs came from the private KxCraft 1.0.24 Packwiz metafiles. Compile-only copies were staged under:

`C:\Users\panch\AppData\Local\Temp\cmi-0.2.0-baseline-candidate-inputs-20261208`

The Gradle source set contained 28 JARs: 26 candidate mod JARs from the staged `modpack-mods` directory and the two explicit candidate JARs under `candidate-jars`. The 11 committed pins all matched SHA-256. No earlier Create: Radars JAR was present in either classpath directory, and no Security Breach JAR was present or required.

| Input | Version / artifact | SHA-256 |
|---|---|---|
| Create: Radars | `5.1.3-1.21.1`, `create_radar-5.1.3-1.21.1.jar` | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` |
| Create | `6.0.10` | `EF87FE5709F1BA1F5B8BB20A2925B5AFB4669E178FD6D8BF10C167759EEFE37A` |
| Create Big Cannons | `5.11.7` | `EA017AB94637032D039899D88404838D173FA0E6286657CAE6A6C3AF459E87CA` |
| Better Targeting | `1.0.0.1` | `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55` |

The other seven pins are recorded in the committed `dependency-hashes.properties` and passed the same verification. Better Targeting and Warium: Better Missiles declare Radars version lower bounds met by 5.1.3; this build validates compilation, not the runtime behavior of those optional integrations.

## Reproduction commands and results

Run from the clean temporary source directory, with the staged candidate input directories:

```powershell
.\gradlew.bat verifyDependencies --offline `
  "-PmodpackDir=C:\Users\panch\AppData\Local\Temp\cmi-0.2.0-baseline-candidate-inputs-20261208\modpack-mods" `
  "-PcandidatesDir=C:\Users\panch\AppData\Local\Temp\cmi-0.2.0-baseline-candidate-inputs-20261208\candidate-jars"

.\gradlew.bat clean build --offline `
  "-PmodpackDir=C:\Users\panch\AppData\Local\Temp\cmi-0.2.0-baseline-candidate-inputs-20261208\modpack-mods" `
  "-PcandidatesDir=C:\Users\panch\AppData\Local\Temp\cmi-0.2.0-baseline-candidate-inputs-20261208\candidate-jars"

.\gradlew.bat check --offline `
  "-PmodpackDir=C:\Users\panch\AppData\Local\Temp\cmi-0.2.0-baseline-candidate-inputs-20261208\modpack-mods" `
  "-PcandidatesDir=C:\Users\panch\AppData\Local\Temp\cmi-0.2.0-baseline-candidate-inputs-20261208\candidate-jars"
```

`git diff --check a4c37aa4b0a0af902ac3223cf23d6d7550df59ab^ a4c37aa4b0a0af902ac3223cf23d6d7550df59ab` was run against the Git objects and passed.

| Check | Result | Evidence |
|---|---|---|
| `verifyDependencies --offline` | PASS | `BUILD SUCCESSFUL`; all 11 committed dependency pins found and matched. |
| `clean build --offline` | PASS | `BUILD SUCCESSFUL`; Java compile, resource processing, JAR packaging, and `check` completed. |
| `check --offline` | PASS | `BUILD SUCCESSFUL`; all 17 registered regression entry points completed successfully. |
| `git diff --check` | PASS | No whitespace errors in the exact baseline commit diff. |

## The 17 committed regression suites

All passed in `clean build`; all passed again in the separately requested `check` run:

1. `guidanceModeRegression` — PASS.
2. `managedGuidanceNbtRegression` — PASS.
3. `geometryIntersectionRegression` — PASS.
4. `radarSpearModeRegression` — PASS.
5. `radarSpearImpactRegression` — PASS.
6. `radarSpearStructuralRegression` — PASS.
7. `radarSpearBlastGeometryRegression` — PASS.
8. `shotContextRegression` — PASS.
9. `shipOwnershipRegression` — PASS.
10. `radarSpearLockRegression` — PASS.
11. `ciwsPolicyRegression` — PASS.
12. `mountedBlockReferenceRegression` — PASS.
13. `ciwsMotionRegression` — PASS.
14. `ciwsCoordinationRegression` — PASS.
15. `projectExplosiveCompatibilityRegression` — PASS.
16. `projectExplosiveInterceptionRegression` — PASS.
17. `projectExplosivePermitRegression` — PASS.

The compiler reported only deprecation and unchecked-operation notes. Some regression output included the console warning that advanced terminal features are unavailable; those suites still returned success.

## Clean artifact

Artifact from the extracted commit:

- Path: `build/libs/create-military-integration-0.1.0-dev.jar` inside the clean source directory above.
- Size: **290,019 bytes**.
- SHA-256: `0C805B394E30B437FFE765C9C00CCC34F146803D9D73A64359B26415D598ECDA`.

This hash is for the artifact built from the exact Cycle 00 commit, unlike the earlier artifact produced from the dirty checkout. It is a validation artifact only, not installed or published.

## Preserved local work excluded from the commit

The following status inventory was captured before adding this report. These paths remain untouched, uncommitted, and excluded from commit `a4c37aa`; the only new local path from this cycle is this report until its documentation-only commit.

**Modified tracked files:**

- `README.md`
- `build.gradle`
- `dependency-hashes.properties`
- `src/main/java/local/cmi/CreateMilitaryIntegration.java`
- `src/main/java/local/cmi/core/CmiConfig.java`
- `src/main/java/local/cmi/core/CmiData.java`
- `src/main/java/local/cmi/mixin/safety/ShotOwnershipMixin.java`
- `src/main/resources/META-INF/neoforge.mods.toml`
- `src/main/resources/cmi.mixins.json`
- `src/test/java/local/cmi/core/ShotContextRegression.java`

**Untracked files:**

- `CMI-SECURITY-BREACH-INTEGRATION.md`
- `logs/2026-11-25-1.log.gz`
- `logs/debug-1.log.gz`
- `logs/debug-2.log.gz`
- `src/main/java/local/cmi/compatibility/CbcCameraTrackingCompatibility.java`
- `src/main/java/local/cmi/compatibility/CbcCameraTrackingDecision.java`
- `src/main/java/local/cmi/compatibility/CbcCameraTrackingExtension.java`
- `src/main/java/local/cmi/compatibility/CbcCameraTrackingExtensionBootstrap.java`
- `src/main/java/local/cmi/compatibility/CbcCameraTrackingTransformer.java`
- `src/main/java/local/cmi/compatibility/CmiMixinConfigPlugin.java`
- `src/main/java/local/cmi/core/CbcProjectileAuthority.java`
- `src/main/java/local/cmi/core/CbcShotLaunchContext.java`
- `src/main/java/local/cmi/core/ClaimProjectileDamageDecision.java`
- `src/main/java/local/cmi/core/ClaimProjectileDamagePolicy.java`
- `src/main/java/local/cmi/core/PresentSecurityBreachBridge.java`
- `src/main/java/local/cmi/core/ProjectileAuthorityRegistry.java`
- `src/main/java/local/cmi/core/SecurityBreachIntegration.java`
- `src/test/java/local/cmi/compatibility/CbcCameraTrackingExtensionRegression.java`
- `src/test/java/local/cmi/core/ClaimProjectileDamageGrantLedgerRegression.java`
- `src/test/java/local/cmi/core/ClaimProjectileDamagePolicyRegression.java`
- `src/test/java/local/cmi/core/ProjectileAuthorityRegistryRegression.java`
- `src/test/java/local/cmi/mixin/compatibility/CbcCameraTrackingRuntimeHarness.java`
- `src/test/resources/META-INF/neoforge.mods.toml`
- `tools/cycle2d.init.gradle`
- `tools/cycle2d/java/local/cmi/validation/Cycle2DGameTests.java`
- `tools/cycle2d/resources/META-INF/neoforge.mods.toml`

## Unrun references and limits

The exact commit still contains historical references to `create-radars-0.4.9.4.jar` in `IMPLEMENTATION_STATUS.md`, `VALIDATION.md`, and seven `tools/Verify-*.ps1` scripts. These files were not changed, and those scripts were not run in Cycle 00.1; they are outside the requested 17 Gradle regressions. Their references should not be mistaken for JARs on the tested compile classpath.

No runtime compatibility, Minecraft startup, gameplay behavior, or optional integration was tested. No classes, mixins, tests, server, Prism profile, KxCraft candidate, or world were modified.

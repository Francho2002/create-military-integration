# CMI 0.2.0 — Cycle 00 baseline

## Reference and scope

- Source HEAD at cycle start: `587862bba617936e1fbeb66bb3817e18e8bc9dad` (`endurece permisos de intercepcion de bombas PE`).
- Working branch: `develop/cmi-0.2.0`, created from that HEAD; `main` was not changed.
- Candidate: private KxCraft 1.0.24, using the exact Create: Radars 5.1.3 artifact declared by its Packwiz metafile.
- No runtime game/server was started. No CMI was installed or published as a mod.
- The checkout already contained unrelated, uncommitted user work before Cycle 00, including security/diplomacy source, tests, logs, and edits to overlapping files. It was preserved. Only Cycle 00 hunks and this report are intended for the baseline commit.

## Candidate versions and hashes

| Component | Candidate version | SHA-256 | Candidate metadata / declared relation |
|---|---:|---|---|
| Minecraft | 1.21.1 | — | Target profile |
| NeoForge | 21.1.265 | — | Target profile |
| Create | 6.0.10 | `EF87FE5709F1BA1F5B8BB20A2925B5AFB4669E178FD6D8BF10C167759EEFE37A` | Radars requires `[6.0.10,6.1.0)` |
| Create: Radars | 5.1.3-1.21.1 | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` | Candidate file `create_radar-5.1.3-1.21.1.jar`; SHA-512 `ec7901d75bf16ca6c1f0507840a0d8e65629e67940b4959401d776b68e45ef3c4e07c329a2507cb9ec70eb1ea4e1bbaf84435585e28e04acc40ce08f0313802a` |
| Create: Better Targeting | 1.0.0.1 | `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55` | Metadata requires `create_radar [0.4.9,)` |
| Warium: Better Missiles | 1.1.0-NEOFORGE | `F4D8F60C09F7F51910F024B33A25A71BBBAA35B3EDBCCF5D4B81E45C7A987FE9` | Metadata optionally requires `create_radar [5.1.1,)`; SHA-512 `9d1e28b21032c7861e8a8c13099a9d5af7773119bf14ed903bbd14c36be861a2ffbe9ac89fc09066c039fa801c33af1b46fc6cbb9e880afa60dc54047d313c71` |

The downloaded Radars JAR matched both hashes in the candidate metafile. The candidate metadata also declares Radars compatible with Minecraft `[1.21.1,1.21.2)`, NeoForge `[21.1,)`, Create `[6.0.10,6.1.0)`, and CBC `[5.11.2,)`; KxCraft uses Create 6.0.10 and CBC 5.11.7. Better Targeting's and Better Missiles' declared Radars lower bounds are satisfied by 5.1.3. These are metadata-level checks, not proof that their optional integrations behave correctly at runtime.

Other candidate dependency versions and hashes remain in `dependency-hashes.properties` and `COMPATIBILITY.md`. Eleven of the 12 build pins correspond to candidate inputs and matched their Packwiz metadata. The twelfth pin is the pre-existing Security Breach compile-only API required by the already-dirty local build; it is not listed in the 1.0.24 candidate Packwiz inventory. Its local SHA-256 matched the pre-existing pin, and it was preserved without changing its dependency declaration.

## Cycle 00 changes

- `dependency-hashes.properties`: replaced the obsolete Radars 0.4.9.4 pin with SHA-256 for the candidate's exact 5.1.3 JAR.
- `build.gradle`: compile input now points to `create_radar-5.1.3-1.21.1.jar`.
- `src/main/resources/META-INF/neoforge.mods.toml`: CMI's required Radars range is pinned to `[5.1.3-1.21.1]`.
- `README.md`: build input and dependency profile now name Radars 5.1.3.
- `COMPATIBILITY.md`: Radars artifact/version/hash row updated.
- `docs/cmi-0.2.0/CYCLE-00-BASELINE.md`: this record.

No third-party JAR was edited. No Warium Better Missiles dependency restriction was changed.

## Validation results

Environment: OpenJDK 21.0.11, Gradle 9.2.1, Windows PowerShell 7.6. Candidate source JARs were copied to a temporary compile-only staging directory after matching their filenames and checksums to KxCraft 1.0.24 Packwiz metafiles. The old server Radars JAR was excluded. The exact Radars 5.1.3 JAR and Better Targeting JAR were supplied as candidate compile inputs. The existing local Security Breach API pin was passed separately because the pre-existing dirty build requires it; it is not part of candidate inventory. This was not a Minecraft runtime instance.

| Check | Result | Evidence / limitation |
|---|---|---|
| Candidate metadata and pinned dependency hashes | PASS | Radars JAR SHA-256/SHA-512 matched; all 12 entries in `dependency-hashes.properties` verified. Eleven align with candidate Packwiz entries; the pre-existing Security Breach API pin is external to candidate inventory. |
| `verifyDependencies --offline` | PASS | Gradle `BUILD SUCCESSFUL`; all 12 pins resolved and matched. |
| `clean build --offline` | PASS | `BUILD SUCCESSFUL`; Java compilation, resources, JAR, and all checks completed. |
| `check --offline` | PASS | `BUILD SUCCESSFUL`; regression entry points executed successfully. |
| `git diff --check` | PASS | No whitespace errors. Git emitted a CRLF/LF advisory for the pre-existing `ShotContextRegression.java`; that file was not changed by Cycle 00. |

### Regression entry points

Each entry point completed successfully in `clean build` and was executed again by `check` (the second run reused up-to-date compilation outputs):

- `cbcCameraTrackingRegression` — PASS (61 assertions).
- `ciwsCoordinationRegression` — PASS.
- `ciwsMotionRegression` — PASS.
- `ciwsPolicyRegression` — PASS.
- `claimProjectileDamageGrantLedgerRegression` — PASS.
- `claimProjectileDamagePolicyRegression` — PASS.
- `geometryIntersectionRegression` — PASS.
- `guidanceModeRegression` — PASS.
- `managedGuidanceNbtRegression` — PASS.
- `mountedBlockReferenceRegression` — PASS.
- `projectExplosiveCompatibilityRegression` — PASS.
- `projectExplosiveInterceptionRegression` — PASS.
- `projectExplosivePermitRegression` — PASS.
- `projectileAuthorityRegistryRegression` — PASS.
- `radarSpearBlastGeometryRegression` — PASS.
- `radarSpearImpactRegression` — PASS.
- `radarSpearLockRegression` — PASS.
- `radarSpearModeRegression` — PASS.
- `radarSpearStructuralRegression` — PASS.
- `shipOwnershipRegression` — PASS.
- `shotContextRegression` — PASS.

The compiler emitted only notes for deprecated and unchecked APIs. A few JavaExec regressions logged that advanced terminal features are unavailable in this console; their checks still passed.

## Compatibility assessment

- **Declarative:** PASS. Candidate mod metadata ranges for Radars, Better Targeting, and Better Missiles admit the selected Radars 5.1.3 version; CMI now requires precisely the candidate version.
- **Compile-time/binary surface:** PASS for static source compilation against the exact Radars JAR and the candidate dependency inputs. No missing Radars types or methods blocked compilation.
- **Runtime/functional:** NOT TESTED. No client, dedicated server, optional Better Targeting/Better Missiles integrations, radar behavior, or gameplay was launched. No functional guarantee is claimed.

The first compile attempt used an intentionally minimal temporary classpath and stopped because it omitted candidate FTB Library, which the pre-existing local source uses (`ChunkDimPos`). The candidate-complete staging inputs were then verified and the requested build and checks passed. This was a staging-input correction, not a repository code change or a Radars incompatibility.

## Artifact

`build/libs/create-military-integration-0.1.0-dev.jar` was produced at 352,616 bytes, SHA-256 `EEEA5A731A3107BFB8C743B483B816FC223A9197C59C992A758278698DEA9D48`. It was built from the full pre-existing dirty worktree plus Cycle 00 changes, so it is **not** an artifact of the Cycle 00 commit alone and is not approved for installation or distribution.

## Remaining work and decision

- No source/API incompatibility with Radars 5.1.3 was detected by the requested offline compile.
- Runtime validation of the mod combination remains pending.
- The KxCraft server, world, Prism profile, CMI installation, and public distribution were not touched.
- `main` remains unchanged. Pre-existing user changes remain uncommitted and unstaged.

Cycle 00's dependency baseline is ready to commit and push to `develop/cmi-0.2.0`; this does not certify runtime compatibility or authorize installation/publication of a CMI mod artifact.

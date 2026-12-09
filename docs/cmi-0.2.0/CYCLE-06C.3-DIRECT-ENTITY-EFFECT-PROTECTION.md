# CMI 0.2.0 — Ciclo 06.C.3: protección de efectos directos sobre entidades

## Dictamen

**NO-GO para cerrar WARIUM-INTEGRATION o iniciar el Ciclo 07.** Se incorporan protecciones localizadas de producción para los impactos y efectos secundarios de armamento acreditados, se conserva el comportamiento nativo de rutas ambientales y de IA, y Cutters queda sometido a los permisos nativos de edición de FTB Chunks. La colocación de minas por `WorkerLandmineDeployProcedure` queda expresamente pendiente de dictamen territorial: es una mutación de una mina hecha por IA nativa, sin autor autenticado, y no se cambió porque el alcance ordena conservar esa IA. Tampoco se ejecutó Minecraft; la aplicación real de mixins sigue pendiente de QA.

La matriz siguiente clasifica individualmente las 66 combinaciones únicas `clase#método#API` del inventario de Warium CE 1.0.4. “Ajena por decisión” significa que CMI deja la llamada original intacta; no declara que esa conducta sea inocua ni que la protejan FTB/otro mod.

## Base y dependencias

- Baseline: `9c76681ecbfbb3da263055616888fcc79c16ea94`, rama `develop/cmi-0.2.0`.
- Warium CE 1.0.4: `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E`.
- FTB Chunks 2101.1.22: `4BA1B3352184FA7F6E2AA4BCA76EDD074867697D62344DFA50DCCCDB4DAB5217`.
- Project: Explosive 0.7.2-beta: SHA-256 `3CBF5A76D8B6123A489DF54F0165C31DF6C5F6993DD07E9506232FCB3F3CEBB2`; se verificó y copió solo a `candidate-jars/` del fixture temporal. No se añadió a `dependency-hashes.properties`, producción ni al JAR.
- `verifyDependencies` conserva las 13 dependencias de producción aprobadas. No se modificaron artefactos ni versiones.

## Cambios de producción

### Autoría, efectos y contextos

`NativeExplosionProtection.selectSourceAuthor()` distingue ausencia legítima de datos CMI de un registro presente. Sin claves de atribución CMI, solo acepta un propietario nativo ya confirmado. Si aparece cualquier campo CMI de atribución, exige el tuple versionado completo mediante `CombatServices.projectileAuthor()`. Datos incompletos, malformados o de versión desconocida no recuperan autoridad desde la propiedad actual de una plataforma. Si el propietario nativo confirmado contradice al autor histórico, la autoría queda desconocida.

`WariumWorldMutationProtection` limita los efectos a callsites auditados y revalida el objetivo en el hilo del servidor, en la dimensión actual, con entidad viva, chunk ya cargado y posición física válida. Con autor confirmado, vuelve a resolver el objetivo y requiere `CombatServices.canEngage()`. Sin autor confirmado aplica la protección conservadora existente de jugadores, territorios protegidos/indeterminados y MineColonies; no neutraliza ni descarta entidades. Las posiciones Sable no se tratan como terreno libre.

La atribución del efecto usa un contexto temporal separado y anidado, con limpieza en `finally`. Solo recibe entidades fuente explícitas del callsite. El contexto se abre en la llamada concreta a efectos secundarios incendiarios, no en la función compartida entera. En particular, `IncindiaryExplosionProcedure` también es invocada por `SummonatorOnTickUpdateProcedure`; esa llamada de maquinaria queda sin contexto CMI y conserva su ruta original. No se propaga autoría a tareas diferidas: la ruta de cohete establece el contexto en el callback cuando este se ejecuta. Los presupuestos de mutación/territorio mantienen sus límites anteriores y no se cargan chunks.

### Cutters

`CuttersTerritoryProtectionMixin` intercepta `CuttersItem.useOn(UseOnContext)` al entrar y devuelve `FAIL` antes del procedimiento de Warium cuando la política niega la edición. `CuttersBlockEditProtection` reutiliza `FTBChunksAPI` y `ClaimedChunkManager.shouldPreventInteraction()` con `FTBChunksExpected.getBlockBreakProtection()` y actor de jugador real; esas son las mismas llamadas que usa `FTBChunks.blockLeftClick()` y el handler `FTBChunks.blockBreak()` del JAR 2101.1.22. No se sustituye la política de FTB por alianzas CMI ni se deduce propietario del `ItemStack`.

La falta de jugador, gestor, dimensión/posición válida, chunk cargado, hilo de servidor o autorización FTB deniega de forma conservadora. MineColonies sigue siendo una protección independiente. Al denegar antes del cuerpo original no se ejecutan el corte, el consumo de durabilidad ni sus efectos de sonido. El comportamiento de cancelación/orden real entre eventos de interacción y el mixin requiere QA runtime.

### Efectos incendiarios compartidos

Los callsites de Fire Bomb, Incendiary Rocket y Fire Shell crean contexto solo alrededor de sus llamadas secundarias concretas. `IncindiaryExplosionProcedure` y `SmallfirexplosionProcedure` filtran el `addEffect` mientras ese contexto está activo. Flares, escape de jet y el Summonator conservan el comportamiento compartido original fuera del contexto protegido.

## Matriz de las 66 rutas `Entity.hurt`, `LivingEntity.addEffect` y `LivingEntity.setHealth`

### `Entity.hurt` — 23 combinaciones

| Ruta | Estado | Decisión/evidencia |
|---|---|---|
| `AIArmorBypassProcedure#execute#Entity.hurt` | Ajena por decisión | Proyectiles de IA nativa; se conserva la IA. |
| `ArmorBypassHeavyGenericProcedure#execute#Entity.hurt` | Protegida | Impacto de munición; objetivo se revalida antes del procedimiento. |
| `ArmorBypassHeavyProcedure#execute#Entity.hurt` | Protegida | Impacto de munición; los argumentos de origen explícitos se acreditan. |
| `ArmorBypassMediumProcedure#execute#Entity.hurt` | Protegida | Impacto de munición. |
| `ArmorBypassPelletProcedure#execute#Entity.hurt` | Protegida | Impacto de munición. |
| `ArmorBypassSpallProcedure#execute#Entity.hurt` | Protegida | Efecto secundario de impacto. |
| `ArmorBypassTinyProcedure#execute#Entity.hurt` | Protegida | Impacto de munición. |
| `EmberParticleProjectileHitsLivingEntityProcedure#execute#Entity.hurt` | Protegida con filtro de fuente | Solo `wariumce:ember_particle_projectile` y `wariumce:flame_thrower_ember`; flares/jet exhaust quedan nativos. |
| `FusionBlastTickProcedure#lambda$execute$2#Entity.hurt` | Protegida conservadoramente | Decisión por objetivo dentro del callback de explosión; fuente/objetivo siguen posiciones distintas del descriptor verificado. |
| `FusionScorchProcedure#execute#Entity.hurt` | Protegida conservadoramente | Daño secundario de arma sin autor inferido; se respetan territorio y PvP. |
| `GeneralArmorBypassProcedure#execute#Entity.hurt` | Protegida | Impacto de munición. |
| `GenericArmorBypassProcedure#execute#Entity.hurt` | Protegida | Impacto de munición. |
| `HEATProjectileHitsLivingEntityProcedure#execute#Entity.hurt` | Protegida | Impacto del proyectil HEAT. |
| `NuclearBlastEntityTickProcedure#lambda$execute$2#Entity.hurt` | Protegida conservadoramente | Decisión por objetivo; no amplía neutralización. |
| `PlayerRadiationDoseProcedure#execute#Entity.hurt` | Ajena por decisión | Dosis/riesgo ambiental. |
| `PlutoniumTouchProcedure#execute#Entity.hurt` | Ajena por decisión | Peligro industrial/ambiental de contacto. |
| `RazorWireEntityWalksOnTheBlockProcedure#execute#Entity.hurt` | Ajena por decisión | Trampa/bloque ambiental; conserva su comportamiento. |
| `ScorchProcedure#execute#Entity.hurt` | Protegida conservadoramente | Efecto de arma; autor no inferido de coordenadas. |
| `SolidEntityHitProcedure#execute#Entity.hurt` | Protegida conservadoramente | El procedimiento no pasa autor; no se inventa. |
| `SpaceScorchProcedure#execute#Entity.hurt` | Protegida conservadoramente | Efecto secundario espacial sin autor inferido. |
| `SulfuricAcidTouchProcedure#execute#Entity.hurt` | Ajena por decisión | Riesgo químico/ambiental. |
| `ToxicCloudEntityProcedure#execute#Entity.hurt` | Ajena por decisión | Nube tóxica ambiental. |
| `WhitePhosphorusHitEntityProcedure#execute#Entity.hurt` | Protegida | Impacto/effecto secundario de munición. |

### `LivingEntity.addEffect` — 39 combinaciones

| Ruta | Estado | Decisión/evidencia |
|---|---|---|
| `AncientCoreTriggerProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Efecto de núcleo/interacción no identificado como impacto militar. |
| `BlastArmorChestplateTickEventProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Mecánica de armadura/equipo preservada. |
| `CIWSSAMProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | IA nativa CIWS; se conserva. |
| `ContaminatedEffectProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Contaminación ambiental. |
| `Contamination1Procedure#execute#LivingEntity.addEffect` | Ajena por decisión | Contaminación ambiental. |
| `Contamination5Procedure#execute#LivingEntity.addEffect` | Ajena por decisión | Contaminación ambiental. |
| `DecimatorAISystemProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | IA nativa hostil. |
| `DecimatorCannonFireProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Ataque de IA nativa; no se altera su IA. |
| `DecimatorFlakProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | IA nativa hostil. |
| `DecimatorPeelerProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | IA nativa hostil. |
| `EradicatorFlakProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | IA nativa hostil. |
| `FlamerAISystemProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | IA nativa hostil. |
| `FlammableFluidEffectProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Riesgo ambiental/industrial. |
| `IncindiaryExplosionProcedure#execute#LivingEntity.addEffect` | Protegida por contexto | Protegida solo desde Fire Bomb/Rocket; la llamada de Summonator queda fuera del contexto. |
| `LightMeltdownProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Fallo/riesgo industrial. |
| `MeltdownProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Radiación por fallo industrial, no impacto militar. |
| `MortarerAIProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | IA nativa hostil. |
| `NVDHelmetTickProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Función de equipo/pantalla preservada. |
| `PistolHandTickProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Estado del arma/mano del jugador, no efecto sobre objetivo. |
| `PlayerRadiationDoseProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Dosis/riesgo ambiental. |
| `PlutoniumTouchProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Peligro industrial/ambiental de contacto. |
| `Rad01ItemProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Objeto/riesgo de radiación. |
| `Rad05TickItemProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Objeto/riesgo de radiación. |
| `Rad10TickItemProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Objeto/riesgo de radiación. |
| `Rad10TickProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Radiación ambiental. |
| `Rad1TickItemProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Objeto/riesgo de radiación. |
| `Rad1TickProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Radiación ambiental. |
| `Rad5TickItemProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Objeto/riesgo de radiación. |
| `Rad5TickProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Radiación ambiental. |
| `RadioactiveCloudEntityProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Nube radiactiva ambiental. |
| `RaidScoutAIProcedure#lambda$execute$4#LivingEntity.addEffect` | Ajena por decisión | IA nativa hostil. |
| `RiflehandtickProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Estado del arma/mano del jugador. |
| `SingleShotHandTickProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Estado del arma/mano del jugador. |
| `SmallfirexplosionProcedure#execute#LivingEntity.addEffect` | Protegida por contexto | Protegida desde Fire Shell; el filtro se aplica al objetivo y no modifica bloque/daño. |
| `SummonationTriggerProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Activación/IA de máquina nativa. |
| `SummonatorOnTickUpdateProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Máquina/IA. Su invocación compartida de `IncindiaryExplosionProcedure` no recibe contexto CMI. |
| `ToxicCloudEntityProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Nube tóxica ambiental. |
| `WeightProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Efecto de estado/equipo, no daño de objetivo. |
| `WorkerDeathProcedure#execute#LivingEntity.addEffect` | Ajena por decisión | Estado de entidad al morir, preservado. |

### `LivingEntity.setHealth` — 4 combinaciones

| Ruta | Estado | Decisión/evidencia |
|---|---|---|
| `DecimatorAISystemProcedure#execute#LivingEntity.setHealth` | Ajena por decisión | Estado interno de IA nativa. |
| `EradicatorAIProcedure#execute#LivingEntity.setHealth` | Ajena por decisión | Estado interno de IA nativa. |
| `FlamerAISystemProcedure#execute#LivingEntity.setHealth` | Ajena por decisión | Estado interno de IA nativa. |
| `ProtoEradicatorAIProcedure#execute#LivingEntity.setHealth` | Ajena por decisión | Estado interno de IA nativa. |

## Matriz de las 34 combinaciones restantes de mutación de bloques

El inventario de 06.C.2 contó 31 combinaciones únicas `setBlock` y tres `destroyBlock`, no 34 instrucciones bytecode ni 34 bloques afectados. Las escrituras de estado/consumo no se confundieron con daño a estructuras. Ninguna ruta se interceptó solo para elevar el porcentaje.

| Rutas `LevelAccessor.setBlock` | Clasificación | Decisión |
|---|---|---|
| `BlockBusterRedstoneOnProcedure#execute`; `BunkerBusterRedstoneOnProcedure#execute`; `ClusterOfBombsRedstoneOnProcedure#execute`; `FissionBombOnTickUpdateProcedure#execute`; `FissionBombRedstoneOnProcedure#execute`; `FusionBombOnTickUpdateProcedure#execute`; `FusionBombRedstoneOnProcedure#execute`; `GasBombRedstoneOnProcedure#execute`; `MediumBombRedstoneOnProcedure#execute`; `SmallBombRedstoneOnProcedure#execute` | Estado/activación/consumo de armamento | Se conserva la transición nativa. La destrucción de bloques objetivo se decide en los callsites de daño ya protegidos, no en estos cambios de estado. |
| `HardpointReloadProcedure#execute`; `MissileHardpointFireProcedure#execute`; `OrdinanceCorePowerProcedure#execute`; `MinigunFireScriptProcedure#execute`; `RACFireScriptProcedure#execute` | Recarga, lanzamiento y estado de montura/munición | Se conserva montaje, consumo y disparo originales. La inspección previa identificó 62 escrituras AIR de `OrdinanceCorePowerProcedure` como ensamblaje/lanzamiento, no daño al objetivo. |
| `ChuteActivateProcedure#execute`; `CrankRotateProcedure#execute`; `CrankRotateProcedure#lambda$execute$0`; `ManualAimerFireProcedure#execute`; `ManualAimerProcedureProcedure#execute`; `NodeTriggerOnTickUpdateProcedure#execute` | Control mecánico y dispositivo | Se preservan las operaciones nativas; no son daño territorial acreditado. |
| `DirtupdateProcedure#execute`; `FuelRodsDepleteProcedure#execute`; `FuelRodsLoadProcedure#execute` | Ambiente/industria | Se preservan actualizaciones y operación industrial. |
| `LootBoxOpenProcedure#execute`; `PaintToolFireProcedure#execute`; `WelderRightclickedOnBlockProcedure#execute`; `SummonationTriggerProcedure#execute`; `SummonatorActivateProcedure#execute`; `SummonatorOnTickUpdateProcedure#execute` | Interacción, recompensa, reparación o maquinaria | Se conserva la funcionalidad original. Paint/Welder son interacción/estado de bloque; no se usa una política de guerra ni permisos militares para reemplazar su permiso original. La cobertura de su área completa requiere QA del flujo de interacción. |
| `WorkerLandmineDeployProcedure#execute` | **Pendiente de dictamen territorial** | El bytecode coloca `AI_MINE` sin jugador/autor. No se cambió para conservar la IA nativa indicada en el alcance; queda pendiente determinar si la colocación de una mina por IA debe restringirse en territorio reclamado. No se presenta como protegida. |

| Rutas `LevelAccessor.destroyBlock` | Estado | Decisión |
|---|---|---|
| `AshUpdateProcedure#execute` | Ajena por decisión | Retira residuo/ash ambiental. |
| `CuttersRightclickedOnBlockProcedure#execute` | **Protegida mediante FTB** | El callsite se alcanza desde Cutters y ahora `CuttersItem.useOn` valida la política de rotura FTB antes de delegar. |
| `SmokeBombDetonateProcedure#execute` | Ajena por decisión | Consume su propio bloque de humo; no se reclasifica como daño estructural a objetivos. |

## Regresiones y validaciones

- Se conserva el conjunto de **32 suites**. `wariumStructuralProtectionRegression`: **123 aserciones deterministas**, incluyendo datos históricos completos/incompletos/malformados/desconocidos y contradicción de autor, políticas de entidad, filtro de Ember, Cutters, contextos anidados y limpieza ante excepción.
- `compileJava --offline`: se ejecutó con Java 21 y el fixture aprobado.
- `verifyDependencies --offline`: **PASS**, 13 dependencias de producción.
- `clean build --offline`: **PASS**, 32 suites; `wariumStructuralProtectionRegression`: 123 aserciones.
- `check --offline`: **PASS**, 32 suites; `wariumStructuralProtectionRegression`: 123 aserciones.
- `git diff --check`: **PASS**; se repetirá sobre el staging exacto antes del commit.
- `tools/Verify-MixinTargets.ps1` con el fixture que incluye Project: Explosive: **PASS**, 259 clases destino/métodos declarados. El script certifica existencia de clases y nombres de métodos; no descriptors completos ni weaving runtime.
- `javap -p -s` contra Warium CE 1.0.4: **PASS**, 23 clases de destino con descriptores exactos. También se verificaron los descriptores nativos de `Entity.hurt`, `LivingEntity.addEffect` y `setHealth` contra el artefacto de Minecraft/NeoForge fijado, y el uso FTB de `getBlockBreakProtection`/`shouldPreventInteraction`.
- `cmi.mixins.json`: **PASS**, JSON parseable.
- El JAR de producción no contiene clases ni artefactos de Project: Explosive; conserva únicamente las integraciones opcionales propias de CMI. No se añadió dependencia obligatoria.
- Sin iniciar Minecraft: no hay validación de inyección, orden de eventos, permisos efectivos dentro del mundo, consumo de durabilidad observado ni pruebas jugables.

## Archivos modificados

- `src/main/java/local/cmi/diplomacy/CuttersBlockEditProtection.java` (nuevo).
- `src/main/java/local/cmi/diplomacy/NativeExplosionProtection.java`.
- `src/main/java/local/cmi/diplomacy/WariumWorldMutationProtection.java`.
- `src/main/java/local/cmi/mixin/warium/` (protecciones localizadas de efectos, scopes de llamadas y Cutters).
- `src/main/resources/cmi.mixins.json`.
- `src/test/java/local/cmi/diplomacy/WariumStructuralProtectionRegression.java`.
- Este informe.

## Limitaciones y decisión

La cobertura es estática/determinista, no jugable. Flares y jet exhaust comparten un procedimiento con Ember, pero quedan explícitamente fuera del guard por sus IDs exactos. El Summonator usa `IncindiaryExplosionProcedure` sin contexto y conserva su funcionamiento. La protección de Cutters consulta la misma decisión FTB de rotura; la integración de cancelación y la durabilidad requieren QA. `WorkerLandmineDeployProcedure` queda pendiente y mantiene NO-GO para cerrar Warium hasta dictamen de SOL. No se añaden hooks globales para `Entity.hurt`, `LivingEntity.addEffect`, `LivingEntity.setHealth`, `Level.setBlock` ni `Level.destroyBlock`; no se conceden permisos adicionales de neutralización, daño o guerra, y se conservan las protecciones independientes de MineColonies.

## Artefacto

- Archivo: `build/libs/create-military-integration-0.1.0-dev.jar`.
- Tamaño: **565.718 bytes**.
- SHA-256: `F63EC628715A88241C467ACBE7971E425A098939D5BC188EF6CA4E818C542A7E`.
- Project: Explosive permanece únicamente en el fixture temporal de verificación; el hash local coincide con el proporcionado por SOL.

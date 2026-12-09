# CMI 0.2.0 — Ciclo 06.C.4: Cierre territorial

## Dictamen

**GO para cerrar WARIUM-INTEGRATION a nivel de desarrollo.** Se resolvieron los bloqueantes de `WorkerLandmineDeployProcedure` y de efectos de nubes tóxicas con procedencia militar acreditada. La auditoría focalizada también separó la radiación invocada por bombas de las rutas industriales compartidas.

Este GO no certifica comportamiento jugable ni afirma que todas las rutas de Warium estén interceptadas. La validación runtime continúa asignada a QA del Ciclo 10. Las rutas anteriores conservan la clasificación del informe [06.C.3](CYCLE-06C.3-DIRECT-ENTITY-EFFECT-PROTECTION.md), actualizada por la matriz de este documento.

## Base y dependencias

- Baseline: `947416c5dcb088ae624df144ddeeda93f008aff1`.
- Rama: `develop/cmi-0.2.0`.
- Java: Microsoft OpenJDK 21.0.11.
- Warium CE 1.0.4: SHA-256 `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E`.
- Project: Explosive 0.7.2-beta se mantuvo en `candidate-jars` únicamente para el verificador opcional; SHA-256 `3CBF5A76D8B6123A489DF54F0165C31DF6C5F6993DD07E9506232FCB3F3CEBB2`. No se añadió a las dependencias de producción ni al JAR.
- `verifyDependencies --offline`: PASS, 13 dependencias fijadas. No se modificaron versiones, hashes ni JAR originales.

## Cambios efectivos

### Colocación de minas del Worker

`WorkerLandmineDeployProtectionMixin` envuelve `WorkerLandmineDeployProcedure.execute(LevelAccessor;DDD)V` y consulta `WariumWorldMutationProtection` con la misma posición `BlockPos.containing(x, y, z)` usada por `setBlock`.

- Territorio cargado y sin reclamar: se ejecuta el procedimiento original.
- Territorio reclamado, MineColonies, territorio/gestor indeterminado, chunk no cargado o posición Sable: se omite el procedimiento completo.
- La denegación también omite `levelEvent(2001, ...)`, que Warium ejecuta después de `setBlock` aunque la escritura falle.

La autorización reutiliza las comprobaciones existentes de hilo, posición física, chunk cargado, FTB Chunks, Sable y MineColonies. No carga chunks, inventa propietario ni cambia la IA del Worker.

### Procedencia de nubes tóxicas

Los únicos orígenes que abren el contexto temporal son:

1. `GasBombHitsBlockProcedure.execute(LevelAccessor, Entity)` → `GasExplosionProcedure.execute(LevelAccessor, DDD)`.
2. `GasBombBlock.wasExploded(Level, BlockPos, Explosion)` → `GasExplosionProcedure.execute(LevelAccessor, DDD)`.

En la llamada exacta a `ServerLevel.addFreshEntity(Entity)`, se marca únicamente una instancia cuyo tipo Java sea `com.wariumce.entity.ToxicCloudDetectorEntity` y exista el contexto de uno de esos dos callsites. La metadata persistente mínima es `cmiWariumToxicCloudProvenance = "military.v1"`. Es **procedencia**, no autoría: no almacena ni infiere UUID, jugador, propietario de montura o autor de lanzamiento.

`ToxicCloudEntityProcedure.execute(LevelAccessor, DDD, Entity)` aplica la política de efectos solo cuando la entidad tiene esa marca. El guard se aplica individualmente a las tres llamadas `LivingEntity.addEffect` y a `Entity.hurt`, mediante `allowEntityEffect`; no descarta la nube ni crea una ruta de neutralización. Cada invocación queda limitada a 256 comprobaciones de efectos. Al agotarse el presupuesto, los efectos adicionales se omiten de forma restrictiva. Los contextos se limpian en `finally`.

Tratamiento de datos:

- Sin marca: nube ambiental, industrial o antigua sin procedencia demostrable; mantiene el comportamiento nativo.
- Marca `military.v1`: origen militar acreditado; los efectos pasan por las protecciones de entidad existentes, sin autor atribuido.
- Marca presente con tipo o versión desconocida: se trata como procedencia no confiable y se protege conservadoramente; no obtiene autoría.

`GasDispenserTickProcedure` y `ToxicDisperseProcedure` crean entidades por sus rutas propias y no pasan por los dos callsites de `GasExplosionProcedure`; permanecen sin marca. No se clasifican todas las nubes por su ID.

### Comprobación de radiación

El bytecode confirma que `FissionBombOnTickUpdateProcedure` y `FusionBombOnTickUpdateProcedure` llaman `Rad1TickProcedure`, cuya llamada a `LivingEntity.addEffect` es síncrona. Esas dos invocaciones abren un contexto separado, sin autor, y sus efectos usan la protección conservadora de entidad con el límite de 256 comprobaciones.

`Rad1TickProcedure` también se llama desde `FuelRods1Block`–`FuelRods4Block`, bloques de uranio y `SummonatorOnTickUpdateProcedure`. Esas llamadas no abren el contexto militar y conservan el comportamiento original industrial. La entidad `RadioactiveCloudDetectorEntity` se construye desde `LightMeltdownProcedure$1`, ruta de meltdown industrial; también queda nativa. No se añadió inmunidad general ni una simulación de temperatura/radiación.

### Cutters

`CuttersBlockEditProtection` ahora exige jugador autenticado en el `PlayerList` del servidor, vivo, no espectador, en la dimensión correcta y con la mano/`ItemStack` exactos. Mantiene `ClaimedChunkManager.shouldPreventInteraction()` y `FTBChunksExpected.getBlockBreakProtection()` como autoridad de rotura, además de MineColonies.

Las posiciones pertenecientes a un subnivel Sable se deniegan antes de consultar FTB o MineColonies como si fueran coordenadas físicas. Identidad o posición no resoluble, chunk no cargado y gestor ausente deniegan. El mixin continúa rechazando en la entrada de `CuttersItem.useOn`, antes del procedimiento que rompe bloques, consume durabilidad o ejecuta los efectos de corte.

## Matriz consolidada de rutas afectadas

| Ruta | Clasificación en 06.C.4 | Alcance |
|---|---|---|
| `WorkerLandmineDeployProcedure#execute#LevelAccessor.setBlock` y su evento posterior | Protegida | Solo despliegue en territorio cargado y sin reclamar; la denegación omite todo el procedimiento. |
| `GasBombHitsBlockProcedure` → `GasExplosionProcedure` → `ToxicCloudDetectorEntity` | Protegida condicionalmente | Marca de origen solo desde el impacto acreditado de bomba; efectos `hurt`/`addEffect` revalidados sin autor inferido. |
| `GasBombBlock.wasExploded` → `GasExplosionProcedure` → `ToxicCloudDetectorEntity` | Protegida condicionalmente | Mismo contrato localizado de procedencia; sin excepción territorial ni permiso nuevo. |
| `GasDispenserTickProcedure` y `ToxicDisperseProcedure` | Ajena a la protección militar por decisión | Rutas ambientales/industriales no marcadas; conservan conducta original. |
| `ToxicCloudEntityProcedure` con metadata ausente | Ajena a la protección militar por decisión | Incluye entidades antiguas sin fuente demostrable; conserva conducta original. |
| `ToxicCloudEntityProcedure` con marca desconocida/malformada | Bloqueada conservadoramente | Se aplican filtros de efectos con autor desconocido; no se concede autoridad. |
| Fission/fusion bomb → `Rad1TickProcedure` | Protegida condicionalmente | Solo durante los dos callsites de bomba verificados; autor desconocido, comprobación por objetivo. |
| Fuel rods/uranium/Summonator → `Rad1TickProcedure` | Ajena a la protección militar por decisión | Riesgo industrial/ambiental; comportamiento original. |
| `LightMeltdownProcedure$1` → `RadioactiveCloudDetectorEntity` | Ajena a la protección militar por decisión | Nube de meltdown industrial; no recibe marca militar. |
| `CuttersItem.useOn` → rotura FTB | Protegida mediante permisos nativos | FTB Chunks, MineColonies, jugador autenticado y coordenadas físicas/Sable verificadas. |
| Otras rutas de daño del inventario de 06.C.3 | Sin cambio | Mantienen la clasificación individual y evidencia del informe 06.C.3; este ciclo no añade hooks generales. |

## Regresiones y validación

- Se mantienen las **32 suites** existentes.
- `wariumStructuralProtectionRegression`: **153 aserciones deterministas**, incluyendo colocación permitida/denegada, ausencia de eventos ante denegación, procedencia de nube ausente/válida/desconocida, Cutters/Sable, autorización de efectos desconocidos, presupuesto de 256 comprobaciones, separación de autoría y limpieza de contextos ante excepción.
- `verifyDependencies --offline`: PASS, 13 dependencias.
- `clean build --offline`: PASS.
- `check --offline`: PASS, 32 suites.
- `git diff --check`: PASS; ejecutado sobre el árbol de trabajo y repetido sobre el staging exacto antes del commit.
- `tools/Verify-MixinTargets.ps1`: PASS, **267 clases destino y nombres de métodos declarados**, usando el fixture aprobado con Project: Explosive opcional. Este verificador no prueba weaving ni valida por sí mismo todos los descriptores.
- `javap -p -c -s` sobre Warium CE 1.0.4: PASS para los descriptores y callsites de Worker, ambos orígenes de GasBomb, spawn de nube, los cuatro efectos de `ToxicCloudEntityProcedure`, las dos llamadas de bomba a `Rad1TickProcedure` y su `addEffect`. También confirmó que Gas Dispenser/Toxic Disperse usan rutas propias y que la nube radiactiva se construye desde `LightMeltdownProcedure$1`.
- `cmi.mixins.json`: parseo PASS.
- Sin iniciar Minecraft: queda pendiente validar aplicación de mixins, permisos efectivos en mundo, sincronización/persistencia de metadata de entidad en sesiones reales, orden de eventos de Cutters y comportamiento jugable. Esas pruebas corresponden a QA del Ciclo 10.

## Archivos del ciclo

- `src/main/java/local/cmi/diplomacy/CuttersBlockEditProtection.java`
- `src/main/java/local/cmi/diplomacy/WariumWorldMutationProtection.java`
- `src/main/java/local/cmi/mixin/warium/WorkerLandmineDeployProtectionMixin.java`
- `src/main/java/local/cmi/mixin/warium/GasBombToxicCloudOriginMixin.java`
- `src/main/java/local/cmi/mixin/warium/GasBombBlockToxicCloudOriginMixin.java`
- `src/main/java/local/cmi/mixin/warium/GasExplosionToxicCloudMarkingMixin.java`
- `src/main/java/local/cmi/mixin/warium/ToxicCloudEntityEffectProtectionMixin.java`
- `src/main/java/local/cmi/mixin/warium/WariumRadiationEffectProtectionMixin.java`
- `src/main/java/local/cmi/mixin/warium/WariumRad1TickEffectProtectionMixin.java`
- `src/main/resources/cmi.mixins.json`
- `src/test/java/local/cmi/diplomacy/WariumStructuralProtectionRegression.java`
- Este informe.

## Artefacto

- `build/libs/create-military-integration-0.1.0-dev.jar`
- Tamaño: **581.530 bytes**.
- SHA-256: `76D7B024AB1F161D30C2E0A088FF977166080B162B6755AD4047D90DAE41705E`.
- Project: Explosive sigue siendo solo una entrada opcional del fixture de verificación; no se empaquetó en el JAR.

# CMI 0.2.0 — Ciclo 06.C.2: protección de mutaciones directas

## Dictamen

**NO-GO para cerrar el Ciclo 06 o afirmar que todas las rutas territoriales de Warium y Better Missiles están protegidas.** Este cambio añade protección de producción para los callsites identificados de `Level.explode`, `LevelAccessor.setBlock` y `LevelAccessor.destroyBlock`. La auditoría del JAR también encontró 66 rutas directas de daño o efectos sobre entidades que no pasan por `ExplosionEvent`; quedan fuera de estos hooks localizados y requieren una decisión de integración de SOL.

La implementación se limita a las rutas con punto de extensión exacto. No añade un hook global de `Level`, no restaura bloques filtrados por FTB u otro mod, no crea entidades fuente y no concede excepciones de guerra.

## Base y dependencias inspeccionadas

Baseline: `37d7627a2ca7c6d7d3cae58fe2b2c6f96ee17b15` — rama `develop/cmi-0.2.0`.

| Artefacto | Versión | SHA-256 |
|---|---|---|
| Warium CE | 1.0.4 | `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` |
| Better Missiles | 1.1.0-NEOFORGE | `F4D8F60C09F7F51910F024B33A25A71BBAA35B3EDBCCF5D4B81E45C7A987FE9` |
| FTB Chunks | 2101.1.22 | `4BA1B3352184FA7F6E2AA4BCA76EDD074867697D62344DFA50DCCCDB4DAB5217` |
| NeoForge | 21.1.265 | Artefactos fijados del proyecto |

`verifyDependencies` validó las 13 dependencias fijadas. No se modificaron los JAR originales ni las declaraciones de dependencia.

## Cambios de producción

### Explosiones

`WariumNativeExplosionCallMixin` y `WariumDeferredNativeExplosionCallMixin` envuelven únicamente las invocaciones exactas de `Level.explode(Entity, double, double, double, float, ExplosionInteraction)` encontradas en Warium CE 1.0.4. El wrapper conserva una huella temporal de fuente, centro y radio durante la llamada síncrona. Así, una explosión con fuente nula se reconoce solo dentro del callsite Warium activo; una explosión nula ajena no se clasifica como Warium.

`NativeExplosionProtection` sigue ejecutándose en `ExplosionEvent.Detonate` con prioridad `LOWEST`, después del puente de Architectury que entrega el evento a FTB Chunks. Solo elimina efectos de las listas actuales del evento. Nunca vuelve a añadir bloques filtrados por otro protector.

Better Missiles 1.1.0 tiene 53 clases superiores inspeccionadas y una ruta directa `Level.explode`: `HunterSpearMissileEntity.explode()`. Se conserva la identidad exacta `more_missiles:hunter_spear_missile`; no se generaliza a cualquier `Projectile`.

### Autoría y efectos de entidades

- La atribución histórica completa se conserva si no contradice un propietario nativo confirmado.
- Una contradicción confirmada devuelve autor desconocido. Nunca se reconstruye el autor histórico desde la propiedad actual de una plataforma.
- Para cada entidad afectada, CMI vuelve a resolver identidad y autorización actuales. Proyectiles afectados ya no quedan exentos de la lista del evento por su tipo.
- Rechazar un efecto solo retira la entidad de `ExplosionEvent` para esa explosión. No llama a `discard()` ni a `neutralize()`, ni modifica `NeutralizationPolicy`.
- Si no hay autor acreditado, se mantienen las protecciones conservadoras de jugadores, territorios reclamados/indeterminados y MineColonies. En territorio cargado sin reclamar se conserva el comportamiento original.
- Al exceder el presupuesto, se restringen las listas del evento; las entidades no se eliminan del mundo.

### Mutaciones directas y diferidas de bloques

`WariumWorldMutationProtection` protege invocaciones específicas de Warium a `LevelAccessor.setBlock` y `LevelAccessor.destroyBlock`. Los wrappers cubren el daño por impactos, procedimientos de daño/degradación, fuego y explosiones secundarias, y los callbacks diferidos de minas y proyectiles identificados. Entre los callsites principales están `TankFireProjectileHitsBlockProcedure`, `DamagesProcedure`, `HeavyCrackProcedureProcedure`, `SmallExplosionProcedure`, `AIMineTriggerProcedure`, `LandMineTriggerProcedure`, `HEATProjectileHitsBlockProcedure`, `LargeAPHitProcedure`, `LargeSolidHitProcedure`, `SmallAPCannonHitProcedure` y los callbacks secundarios de fuego.

La decisión se realiza en la instrucción efectiva de mutación: exige hilo del servidor, posición física válida, chunk ya cargado, datos territoriales resolubles y ausencia de protección de MineColonies o subnivel Sable. Un territorio reclamado, desconocido, descargado o indeterminado bloquea el cambio. Un chunk cargado y sin reclamar conserva la mutación original. Ninguna mutación directa recibe una excepción de guerra nueva.

Las operaciones se acotan a un contexto temporal de la llamada. Límite: 12.000 mutaciones y 256 chunks territoriales por contexto. La consulta de territorio se reutiliza solo dentro de esa operación; las tareas diferidas abren un contexto nuevo al ejecutarse. No se cargan chunks ni se crean tareas globales. `finally` limpia los contextos ante retorno o excepción.

## Matriz de cobertura estática

El barrido con `javap` cubrió 616 clases superiores de `com.wariumce.procedures` del JAR fijado: 454 instrucciones directas, agrupadas en 169 combinaciones únicas clase/método/API. Los 189 nombres de clases Warium declarados como destinos de mixin existen en el JAR.

| Familia/ruta | Estado | Evidencia y límite |
|---|---|---|
| `Level.explode` de Warium en `execute` y callbacks diferidos | **Protegida mediante integración acreditada** | 41 combinaciones clase/método cubiertas; incluye fuentes nulas solo dentro de la huella exacta de llamada. |
| `LevelAccessor.setBlock` de daño/impacto/efectos de bloque | **Protegida mediante integración acreditada** | 55 de 86 combinaciones clase/método cubiertas; la política bloquea terrenos protegidos y conserva los cargados sin reclamar. |
| `LevelAccessor.destroyBlock` de impactos/minas diferidas | **Protegida mediante integración acreditada** | 39 de 42 combinaciones clase/método cubiertas. |
| `HunterSpearMissileEntity` de Better Missiles | **Protegida mediante integración acreditada** | Su evento de explosión usa el ID de entidad exacto; su llamada a `TankFireProjectileHitsBlockProcedure` queda dentro del hook Warium de impacto. No se infiere identidad desde `TargetShip`/`LauncherShip`. |
| Otros `Level.explode` de Better Missiles | **No observados en el artefacto fijado** | Escaneo de las 53 clases superiores; no demuestra comportamiento runtime. |
| 31 combinaciones restantes de `setBlock` | **Ajenas a los callsites de daño cubiertos; clasificación indicada abajo** | Incluyen consumo/estado de armamento, montaje y munición, reparación, colocación, controles mecánicos, herramientas y actualizaciones ambientales. No se interceptaron indiscriminadamente. |
| `AshUpdateProcedure`, `CuttersRightclickedOnBlockProcedure`, `SmokeBombDetonateProcedure` | **Fuera de los hooks militares; queda una decisión territorial para SOL** | Ash elimina residuo; Smoke Bomb consume su propio bloque; Cutters elimina Razor Wire, cobwebs, barras, enredaderas y wire fence mediante un procedimiento manual sin identidad de jugador. La protección territorial de esa herramienta requiere una política explícita; no se le atribuyó un jugador ficticio. |
| Daño/efectos directos de entidades fuera de explosiones | **Pendiente de integración; no protegido por este cambio** | Escaneo identificó 66 combinaciones clase/método que invocan `Entity.hurt`, `LivingEntity.addEffect` o `LivingEntity.setHealth`. Incluyen impactos, armaduras, nubes tóxicas/radiactivas, contaminación, radiación y IA. Filtrarlas exige clasificar rutas y atribución individual; no se añadió un hook global. |
| Coordenadas internas de subniveles Sable | **Bloqueadas conservadoramente** | La consulta usa posición física; una coordenada PlotGrid o posición física no resoluble no se trata como territorio libre. No se habilita actuación Sable nueva. |

Las 31 combinaciones `setBlock` fuera de los hooks de daño incluyen consumo/estado de bombas, `HardpointReloadProcedure`, `MissileHardpointFireProcedure`, `OrdinanceCorePowerProcedure` (el bytecode elimina componentes del dispositivo y crea proyectiles), estados de Minigun/RAC, control de chute/manivela/aimer/nodos, fuel rods, loot box, pintura, soldadura, colocación de minas y actualización de terreno. La inspección de `OrdinanceCorePowerProcedure` confirmó que sus 62 escrituras a aire forman parte del montaje/lanzamiento del artefacto; no son una rutina de daño a bloques objetivo.

La matriz no afirma que el daño ordinario de entidad de esas familias quede cubierto por el filtro de explosiones. En particular, `MeltdownProcedure` aplica `LivingEntity.addEffect(RADIATION)` además de colocar ceniza; otras rutas de radiación, toxicidad e impactos también llaman directamente a métodos de daño/efecto.

## Regresiones

Se amplió `wariumStructuralProtectionRegression` a **92 aserciones deterministas**, ejercitando los predicados usados por producción para territorio reclamado/no reclamado/indeterminado, MineColonies, fuente y autor contradictorios, fuente nula con huella coincidente, filtrado de entidades, presupuestos, y limpieza del contexto temporal. Estas pruebas no demuestran que los mixins se apliquen dentro de Minecraft.

## Validación

- Java: Microsoft OpenJDK 21.0.11.
- `verifyDependencies --offline`: **PASS**, 13 dependencias.
- `clean build --offline`: **PASS**, 32 suites; `wariumStructuralProtectionRegression`: 92 aserciones.
- Verificación estática Warium: **PASS** para existencia de los 189 destinos; `javap -p -s` confirmó **60/60 descriptores `@WrapMethod` en 46 clases**, además de los descriptores y callsites exactos de las 135 combinaciones cubiertas de `Level.explode`, `LevelAccessor.setBlock` y `LevelAccessor.destroyBlock`.
- Verificador general `tools/Verify-MixinTargets.ps1`: **PENDIENTE/BLOQUEADO** porque el fixture no contiene la dependencia opcional Project: Explosive y termina al faltar `lil1llilol11.lo1i1iloioil.l0io0i1o00lll00olo0110ii`. No se relajó el verificador.
- `check --offline`: **PASS**, 32 suites; `wariumStructuralProtectionRegression`: 92 aserciones.
- `git diff --check`: **PASS**. Se repetirá también sobre el staging exacto antes del commit.
- Minecraft/runtime: **no ejecutado**, según las restricciones.

## Archivos del ciclo

- `src/main/java/local/cmi/diplomacy/NativeExplosionProtection.java`
- `src/main/java/local/cmi/diplomacy/WariumWorldMutationProtection.java`
- `src/main/resources/cmi.mixins.json`
- `src/main/java/local/cmi/mixin/warium/` — 17 mixins localizados para procedimientos, callbacks diferidos y explosiones Warium.
- `src/test/java/local/cmi/diplomacy/WariumStructuralProtectionRegression.java`
- Este informe.

## Artefacto

- Archivo: `build/libs/create-military-integration-0.1.0-dev.jar`.
- Tamaño: **541.079 bytes**.
- SHA-256: `35F5692F377DF5F4A31725B6FC32DF73F7578EC5A6876441E60F65B77E7195DE`.

## Trabajo que requiere dictamen de SOL

1. Clasificar y asignar integración a las 66 rutas directas de daño/efectos de entidades, o confirmar que parte de ellas queda expresamente fuera de la protección territorial militar.
2. Decidir si `CuttersRightclickedOnBlockProcedure` debe respetar territorios reclamados y, en ese caso, cómo conservar la autorización nativa del jugador sin inferirla del `ItemStack`.
3. Completar QA runtime y la verificación general de mixins cuando esté disponible el fixture opcional de Project: Explosive.

Por estos puntos, el cambio aporta protección efectiva localizada, pero no cierra el alcance general de Cycle 06.C ni habilita Cycle 07.

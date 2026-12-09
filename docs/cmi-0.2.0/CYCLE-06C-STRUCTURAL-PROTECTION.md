# CMI 0.2.0 — Cycle 06.C: Structural Protection

## Dictamen

La auditoría estática confirma cobertura territorial conservadora para las rutas estructurales propias de Radar Spear y para los bloques de explosiones convencionales procesadas por FTB Chunks. No confirma cobertura completa de las modificaciones directas ni del daño a entidades de Warium CE y Better Missiles.

**NO-GO para afirmar que Cycle 06.C deja protegidas todas las rutas de daño de Warium y Better Missiles.** Las rutas nativas que carecen de atribución CMI y modifican bloques directamente no atraviesan necesariamente el filtro de FTB Chunks. No se añadió un guard global: el artefacto contiene muchos procedimientos con efectos distintos, algunos ajenos a daño militar, y varios no identifican al atacante. Interceptarlos de forma general alteraría herramientas, redstone y otros comportamientos sin una atribución ni una matriz de puntos de extensión completa.

No se modificó código de producción, física, daño, guiado, dependencias, mixins ni perfiles. Se agregó una regresión determinista de los contratos territoriales ya usados por producción y este informe para que las limitaciones queden explícitas antes de cualquier integración posterior.

## Dependencias y evidencia

Se inspeccionaron los artefactos del fixture fijado; no se cambiaron:

| Artefacto | Versión | SHA-256 |
|---|---|---|
| Warium CE | 1.0.4 | `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` |
| Better Missiles | 1.1.0-NEOFORGE | `F4D8F60C09F7F51910F024B33A25A71BBBAA35B3EDBCCF5D4B81E45C7A987FE9` |
| FTB Chunks | 2101.1.22 | `4BA1B3352184FA7F6E2AA4BCA76EDD074867697D62344DFA50DCCCDB4DAB5217` |

La inspección de bytecode se realizó con `javap` sobre esos JAR exactos. Es evidencia estática; no se inició Minecraft.

## Matriz de cobertura

| Ruta | Protección acreditada | Resultado y límite |
|---|---|---|
| Radar Spear, `direct_sable` | Autoría/objetivo CMI, primera colisión Sable, corredor, protecciones independientes, verificación FTB y revalidación antes de escribir | Conservadora: solo continúa con territorio FTB sin reclamar. No concede una excepción estructural de guerra para esta escritura personalizada. |
| Radar Spear, `explosive_sable` | Revalida territorio y `CombatServices.isProtected` por cada bloque candidato; geometría y presupuestos acotados | Conservadora: las posiciones reclamadas permanecen protegidas; sin excepción estructural nueva. |
| Impacto directo gestionado de Radar Spear contra entidad | Verifica el perfil de un solo uso, identidad/autoría, objetivo actual, `CombatServices.isProtected` y `canEngage` | Contrato inspeccionado estáticamente; faltan pruebas runtime. No equivale a autorización estructural. |
| Explosión CMI con proyectil reconocido y marca `cmiManagedShot`/`cmiManaged` | `CreateMilitaryIntegration.explosion` evalúa entidades afectadas y bloques; las protecciones de CMI se vuelven a consultar. `FtbTerritoryExplosionContext` limita la excepción bilateral a la evaluación de chunks de FTB | Cobertura de código estática para explosiones acreditadas. No amplía familias reconocidas ni neutralizables. Runtime pendiente. |
| Explosión vanilla de Warium sin marca CMI | FTB Chunks vuelve a filtrar `Explosion.getToBlow()` por chunk | Cubre la lista de bloques de esa explosión según la configuración y los permisos nativos. El bytecode de `FTBChunks.explosionDetonate(Level, Explosion, List<Entity>)` no lee ni filtra el parámetro de entidades; CMI sale temprano para fuentes sin marca gestionada. No se acredita protección territorial del daño a entidades. |
| Modificaciones directas de bloques de procedimientos Warium | Ninguna protección CMI/FTB general acreditada | **Sin cobertura acreditada.** Se observaron `LevelAccessor.setBlock`/`destroyBlock` en procedimientos de explosión, impactos, degradación de bloques y efectos diferidos. Estas escrituras pueden ocurrir fuera de `Explosion.getToBlow()` y por tanto no heredan el filtro por chunk. |
| Better Missiles Hunter Spear | La explosión con `ExplosionInteraction.TNT` atraviesa la ruta vanilla de bloques de FTB; la explosión con `NONE` no solicita daño de terreno | No se acredita el filtro de entidades por FTB ni por CMI: el proyectil no tiene una atribución CMI verificada y CMI no usa `TargetShip`/`LauncherShip` como UUID de propietario. La rutina Warium previa también tiene efectos directos/diferidos sin cobertura demostrada. |
| Fire Spear, Seeker Spear, Strike Spear y demás rutas nativas Warium | Solo se conserva su comportamiento original y la protección nativa que efectivamente atraviese cada ruta | No se infiere protección por heredar de `Projectile`. Algunas rutinas directas no exponen un autor y permanecen sin cobertura CMI acreditada. |
| Actuación sobre subniveles Sable | Sable Cleanup sigue siendo fuente de propiedad | No se habilitó ninguna capacidad nueva. Las rutas estructurales Sable personalizadas continúan sometidas al bloqueo conservador de territorio reclamado. |

## Evidencia concreta de rutas no cubiertas

- `FTBChunks.explosionDetonate(Level, Explosion, List<Entity>)` copia, limpia y vuelve a llenar `Explosion.getToBlow()` mediante su predicado por chunk. El bytecode no consulta la lista de entidades.
- `HunterSpearMissileEntity.explode()V` llama a `TankFireProjectileHitsBlockProcedure.execute(LevelAccessor, double, double, double, Entity)`; luego invoca `Level.explode` con potencia `4.0` e interacción `TNT` y potencia `9.0` e interacción `NONE`.
- `TankFireProjectileHitsBlockProcedure` delega en `DamagesProcedure`, `HeavyCrackProcedureProcedure` y `SmallExplosionProcedure`, además de encolar trabajo diferido. `SmallExplosionProcedure.execute(LevelAccessor, double, double, double)` llama directamente a `LevelAccessor.setBlock`.
- También se verificaron escrituras directas en `FissionExplosionProcedure`, `FusionExplosionProcedure`, `SpaceFissionExplosionProcedure` y `SpaceFusionExplosionProcedure`; el inventario completo incluye numerosas rutinas de impacto, daño, herramientas y actualización que requieren clasificación individual antes de cualquier hook.
- Las escrituras directas no constituyen autorización CMI. No se infiere identidad por proximidad ni se usan `TargetShip` o `LauncherShip` como identidad de jugador.

## Regresiones

Se agregó `wariumStructuralProtectionRegression` al `check`. La suite ejecuta las funciones de producción `FtbTerritoryAdapter.protects`, `protectsExplosion`, `allowsStructuralWarDamage` y `FtbTerritoryExplosionContext.permitsChunk` con datos deterministas.

La cobertura comprueba territorio sin reclamar, identidades desconocidas, gestor/chunk/posición indeterminados, propietario y aliado, territorio neutral, hostilidad unilateral, separación entre combate y daño de terreno, excepción de guerra únicamente con acción acreditada, dimensión y posición válidas, y rechazo de excepción para territorio propio, aliado o sin reclamar.

Estas pruebas verifican contratos de decisión; no prueban la aplicación real de mixins, las listas de eventos dentro de Minecraft ni el comportamiento runtime de Warium/Better Missiles.

## Mixins, integraciones y límites

No se modificó ningún mixin ni descriptor. El mixin existente `FtbChunksWarExplosionMixin` conserva su alcance localizado: llama al método original de FTB y solo habilita su predicado de chunk dentro de un contexto de explosión CMI acreditado. No altera globalmente `allowExplosions()` ni elimina el handler de FTB Chunks.

La integración adicional de modificaciones directas Warium queda bloqueada hasta disponer de puntos de extensión finitos, clasificados por ruta, que preserven las protecciones independientes y no requieran autoría inventada. La cobertura de daño a entidades de explosiones nativas también requiere un contrato de atribución y protección autorizado. Este informe no declara esas familias protegidas.

## Validación

Resultados de esta copia exacta:

- Java: **Microsoft OpenJDK 21.0.11**.
- `verifyDependencies --offline`: **PASS**, 13 dependencias fijadas.
- `clean build --offline`: **PASS**, build completa; también ejecutó las regresiones integradas.
- `check --offline`: **PASS**, 32 suites (las 31 existentes más `wariumStructuralProtectionRegression`).
- `wariumStructuralProtectionRegression`: **PASS**, 34 aserciones deterministas.
- `git diff --check` y `git diff --cached --check`: **PASS**; el staging contiene solamente `build.gradle`, la regresión nueva y este informe.
- Inspección de descriptores de mixins modificados: **No aplica; no se modificaron mixins**.
- Comprobación estática del mixin existente contra FTB Chunks 2101.1.22: **PASS**. `explosionDetonate` coincide con `(Level, Explosion, List)void`; la lambda de chunk coincide con `(ChunkDimPos)Boolean`.
- Minecraft/runtime: **No ejecutado**, conforme a la instrucción.

El build generó `build/libs/create-military-integration-0.1.0-dev.jar`, de **502.567 bytes**, SHA-256 `783ECAD89BD42A4D38533FBE15566681DCE534D1B49618AB1C2F18B61DE081D7`. No contiene cambios de producción y no redistribuye Better Missiles.

## Archivos

- `build.gradle`: registra la suite determinista y la agrega a `check`.
- `src/test/java/local/cmi/diplomacy/WariumStructuralProtectionRegression.java`: regresión de los contratos territoriales existentes.
- Este informe.

Artefacto CMI: `build/libs/create-military-integration-0.1.0-dev.jar`, 502.567 bytes, SHA-256 `783ECAD89BD42A4D38533FBE15566681DCE534D1B49618AB1C2F18B61DE081D7`.

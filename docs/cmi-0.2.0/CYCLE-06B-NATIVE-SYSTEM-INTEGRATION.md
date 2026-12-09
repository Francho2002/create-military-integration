# CMI 0.2.0 — Cycle 06.B: Native System Integration

## Resultado

La integración administrativa de este subciclo compila y sus regresiones deterministas pasan. La propiedad de componentes terrestres compatibles se captura solo al confirmar su colocación autenticada. Las operaciones originales de Better Missiles que modifican un radar, nodo o hardpoint reconocido ahora comprueban la propiedad vigente en el servidor.

Esto no acredita el comportamiento jugable de los menús, enlaces, recarga de hardpoints ni interfaces: no se inició Minecraft. Las funciones nativas de actuación de Warium y Better Missiles se conservaron; CMI no les añadió guiado, disparo, daño ni autoridad de neutralización.

## Base y dependencias

- Rama de trabajo: `develop/cmi-0.2.0`.
- Baseline: `d096e76f11b3a2c216785cd75bcfb9d0a80cf425`.
- Java: 21.0.11 LTS.
- `verifyDependencies` reconoce 13 hashes fijados.
- Better Missiles: `more_missiles-1.1.0-NEOFORGE.jar`, `modId=more_missiles`, 1,808,524 bytes, SHA-256 `F4D8F60C09F7F51910F024B33A25A71BBAA35B3EDBCCF5D4B81E45C7A987FE9`.
- El JAR de Better Missiles sigue como dependencia externa de compilación. El artefacto de CMI no contiene clases `dev/lumareth/moremissiles/`.
- `neoforge.mods.toml` declara Better Missiles como requisito exacto `1.1.0-NEOFORGE` para ambos lados. No se cambió ningún JAR original ni se alteró el conjunto de 13 dependencias.

## Cambios efectivos

### Propiedad de componentes

`NativeComponentOwnershipPolicy` define una allowlist por clase. `NativeConfigurationService.supportsPlacementCapture()` delega en ella y conserva el flujo ya existente de captura posterior a colocación: jugador autenticado, hilo del servidor, colocación confirmada, BlockEntity cargada e idéntica, terreno y ausencia de una propiedad anterior o identidad nativa.

La captura cubre las familias CBC ya aceptadas y los componentes de este ciclo: Radar Spear cargado/vacío, hardpoints Fire/Seeker/Strike, Rotary Auto Cannon, Better Missiles Radar Control Node, hardpoints externos/internos y Wingtip. No se amplía a BlockEntity genéricas. Subniveles Sable continúan excluidos de esta captura y usan exclusivamente Sable Cleanup.

`TargetShip` y `LauncherShip` no se leen como UUID de propietarios. Tampoco se recupera autoridad desde una posición histórica, cercanía, primer uso o reemplazo arbitrario del bloque. Si el dueño del componente vigente no puede confirmarse, la configuración gestionada queda denegada.

### Better Missiles Radar Toolkit

`RadarToolkitAuthorizationMixin` coloca una compuerta en el `useOn()` original; el toolkit conserva su modo, NBT, mensajes y mutación nativos si la operación supera la validación. Antes de modificar un componente reconocido se vuelven a comprobar jugador autenticado, instancia exacta, dimensión, distancia y propietario actual.

El emparejamiento original se limita a los casos que corresponden con sus ramas de bytecode:

- Radar físico → Radar Control Node, cuando el objetivo no tiene el tag original `LINKABLE`.
- Radar Control Node → hardpoint, cuando el objetivo sí tiene el tag original `LINKABLE`.

Ambos extremos deben estar cargados, en la misma dimensión y tener el mismo propietario confirmado. La selección intermedia queda asociada en memoria al jugador, dimensión, mano, mismo `ItemStack`, posición y BlockEntity exacta; expira a los 600 ticks, se invalida ante cambios o falta de autorización y se elimina al desconectar o parar el servidor. El límite simultáneo es 1.024 sesiones. No se cargan chunks.

Los componentes Warium Fire/Seeker/Strike y Rotary quedan como `CONFIGURATION_ONLY`: el canal nativo solo se permite si el bloque está marcado `LINKABLE` y el propietario está autorizado; no se convierten en extremos de enlace de Better Missiles. No se crea una segunda red. Una coordenada persistida por el toolkit sigue siendo dato nativo de Better Missiles y no se acepta como prueba de red, propiedad o autoridad CMI.

### Radar Control Node

Los mixins dejan intacto el menú original de Create/Better Missiles y verifican al propietario vigente al abrirlo, en `canPlayerUse()`, al procesar el botón del menú y justo antes de guardar. La guarda de guardado rechaza también referencias nulas o un componente distinto del `contentHolder`; en cliente conserva el flujo original. Un nodo dentro de Sable solo puede superar la validación si se resuelve su propietario actual mediante Sable Cleanup y la referencia montada correspondiente; esto no habilita actuación Sable.

Las consultas de estado de solo lectura y las demás interacciones originales permanecen disponibles. CMI no escribe NBT arbitrario ni exige OP.

### Componentes de Warium y Better Missiles

| Familia | Resultado del Ciclo 06.B |
|---|---|
| Radar Spear cargado/vacío | Se preservan los controles existentes, `NativeRadarNetworkBinding` y la identidad por componente; la captura autenticada de colocación se conserva. No se trata una referencia física guardada como autoridad de red. |
| Fire Spear y Seeker Spear | Captura de propietario en nueva colocación autenticada. No se añade actuación CMI ni se cambia el guiado o la neutralización. |
| Strike Spear | Captura administrativa únicamente. Su proyectil sigue fuera de la allowlist militar/neutralizable. |
| Rotary Auto Cannon | Captura administrativa únicamente; no se agrega un controlador ni permiso de disparo. |
| CIWS nativo de Warium | Entidad nativa, sin nueva propiedad de BlockEntity ni modificación de actuación. |
| Better Missiles Radar Control Node | Menú original mantenido, con autorización del servidor en apertura, uso y escritura. |
| Better Missiles Radar Toolkit | Enlaces y ajustes de canal nativos con comprobación de dueño de ambos extremos reconocidos. No se crea autoridad CMI persistente. |
| Better Missiles hardpoints y Wingtip | Propiedad capturada en colocación autenticada. Se conserva el mecanismo original; sin automatización CMI ni neutralización nueva. |
| Otras familias o componentes sin contrato acreditado | No se promueven por herencia o semejanza; conservan el comportamiento original fuera de la integración descrita. |

No se modificó la carga/descarga de Warium, los tickets predictivos de Better Missiles, sus proyectiles o propiedades de daño. No se habilitaron redes múltiples ni se eligió un radar arbitrario. `NativeRadarNetworkBinding` sigue validando la asociación existente de Radar Spear; el consumidor CMI no se declara endpoint nativo de red.

## Regresiones

Se amplió `WariumCompatibilityRegression` de 38 a **70 aserciones**; no se agregó una suite Gradle nueva. Las pruebas cubren allowlist de captura, exclusión de BlockEntity genéricas, clasificación de endpoints, restricciones de emparejamiento, selección distante y caducada, cambios de jugador/dimensión/mano/herramienta, pérdida o sustitución de la fuente, autorización vigente de ambos extremos, owner mismatch, fixture de `NeoForgeData`, preservación de `TargetShip` como dato no propietario, identidad contradicha, clases del menú original y límites de neutralización. Las pruebas ejercen los helpers de producción; no ejecutan mixins ni menús dentro de Minecraft.

`check --offline`: **PASS**, 31 suites:

| Suite | Resultado | Suite | Resultado |
|---|---|---|---|
| `automaticWeaponIntegrationRegression` | PASS | `betterTargetingIntegrationRegression` | PASS |
| `cbcCompatibilityRegression` | PASS | `ciwsCoordinationRegression` | PASS |
| `ciwsMotionRegression` | PASS | `ciwsPolicyRegression` | PASS |
| `ftbDiplomacyIntegrationRegression` | PASS | `ftbDiplomacyRegression` | PASS |
| `ftbOperationalPolicyRegression` | PASS | `ftbTerritoryRegression` | PASS |
| `geometryIntersectionRegression` | PASS | `guidanceModeRegression` | PASS |
| `guidedMunitionsIntegrationRegression` | PASS | `managedGuidanceNbtRegression` | PASS |
| `mountedBlockReferenceRegression` | PASS | `nativeConfigurationRegression` | PASS |
| `nativeControlsIntegrationRegression` | PASS | `operationalCoreRegression` | PASS |
| `projectExplosiveCompatibilityRegression` | PASS | `projectExplosiveInterceptionRegression` | PASS |
| `projectExplosivePermitRegression` | PASS | `radarSpearBlastGeometryRegression` | PASS |
| `radarSpearImpactRegression` | PASS | `radarSpearLockRegression` | PASS |
| `radarSpearModeRegression` | PASS | `radarSpearStructuralRegression` | PASS |
| `sableOwnershipAdapterRegression` | PASS | `safetyPerformanceRegression` | PASS |
| `shipOwnershipRegression` | PASS | `shotContextRegression` | PASS |
| `wariumCompatibilityRegression` | PASS (70 aserciones) | | |

## Validación

- `verifyDependencies --offline`: PASS, 13 hashes.
- `clean build --offline`: PASS; también completó `check`.
- `check --offline`: PASS, 31 suites.
- `git diff --check`: PASS antes de añadir este informe; debe repetirse sobre el diff documental final antes del commit.
- SHA-256 del Better Missiles del fixture: coincide exactamente con el aprobado.
- Tamaño y SHA-256 del artefacto `build/libs/create-military-integration-0.1.0-dev.jar`: **499,731 bytes**, `9CCA71B533902DF1A9DFFD59597C108A98317325EDBEB65D231F630DAE4B9427`.
- `javap -p -s` sobre el JAR fijado: PASS para los cinco descriptores usados por los mixins:
  - `RadarToolkitItem.useOn(UseOnContext)InteractionResult`.
  - `RadarControlNodeBlock.useWithoutItem(BlockState, Level, BlockPos, Player, BlockHitResult)InteractionResult`.
  - `RadarControlNodeBlockEntity.canPlayerUse(Player)Z`.
  - `RadarControlNodeMenu.clickMenuButton(Player, int)Z`.
  - `RadarControlNodeMenu.saveData(RadarControlNodeBlockEntity)V`.
- JSON de `cmi.mixins.json` y `en_us`, `es_ar`, `es_es`: PASS; clases de mixin presentes y nuevas claves de traducción completas.
- Inspección del JAR de CMI: PASS, no contiene clases de Better Missiles.

El verificador general histórico `tools/Verify-MixinTargets.ps1` queda **INCOMPLETO** en este fixture porque no está disponible el target opcional de Project: Explosive (`lil1llilol11.lo1i1iloioil.l0io0i1o00lll00olo0110ii`). No se modificó ni debilitó el verificador. Los cinco descriptores nuevos se verificaron por separado contra el JAR fijado de Better Missiles; esto no se presenta como aplicación runtime de los mixins.

## Archivos modificados

- `src/main/java/local/cmi/CreateMilitaryIntegration.java`
- `src/main/java/local/cmi/core/BetterMissilesNativeControls.java` (nuevo)
- `src/main/java/local/cmi/core/NativeComponentOwnershipPolicy.java` (nuevo)
- `src/main/java/local/cmi/core/NativeConfigurationService.java`
- `src/main/java/local/cmi/mixin/warium/RadarToolkitAuthorizationMixin.java` (nuevo)
- `src/main/java/local/cmi/mixin/warium/RadarControlNodeBlockAuthorizationMixin.java` (nuevo)
- `src/main/java/local/cmi/mixin/warium/RadarControlNodeEntityAuthorizationMixin.java` (nuevo)
- `src/main/java/local/cmi/mixin/warium/RadarControlNodeMenuAuthorizationMixin.java` (nuevo)
- `src/main/resources/META-INF/neoforge.mods.toml`
- `src/main/resources/cmi.mixins.json`
- `src/main/resources/assets/create_military_integration/lang/en_us.json`
- `src/main/resources/assets/create_military_integration/lang/es_ar.json`
- `src/main/resources/assets/create_military_integration/lang/es_es.json`
- `src/test/java/local/cmi/core/WariumCompatibilityRegression.java`
- Este informe.

## Límites pendientes

No se inició Minecraft ni se instalaron componentes. Queda para QA autorizado comprobar visualmente el menú, el toolkit en cada modo, interacción duplicada entre manos, persistencia real de `NeoForgeData`, recarga cargado/vacío, sincronización, Sable, vinculación y desvinculación de radar y limpieza de sesiones al cerrar conexión. Tampoco se afirma compatibilidad funcional CMI de Fire/Seeker/Strike, CIWS, Rotary Auto Cannon o Hunter Spear. No se cambió diplomacia, territorio, física, guiado, perfil destructivo, neutralización, comandos, servidor ni KxCraft.

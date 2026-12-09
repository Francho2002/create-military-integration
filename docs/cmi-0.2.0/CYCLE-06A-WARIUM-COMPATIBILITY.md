# CMI 0.2.0 — Cycle 06.A: Warium Compatibility

## Dictamen del subciclo

La auditoría estática y las regresiones deterministas de Cycle 06.A terminaron correctamente. Better Missiles fue verificado por hash, agregado únicamente al fixture aislado de dependencias y fijado en el verificador de CMI. No se implementó una integración nueva de control, propiedad, guiado, radar ni daño para Better Missiles.

La compatibilidad declarativa y varios contratos de código están verificados estáticamente. El funcionamiento dentro de Minecraft permanece pendiente de pruebas runtime autorizadas. Este informe no inicia Cycle 06.B.

## Alcance y cambios

Cambios preparados en el checkout de desarrollo:

- `build.gradle`: agrega Better Missiles como dependencia externa de compilación, registra `wariumCompatibilityRegression` y la incorpora a `check`.
- `dependency-hashes.properties`: fija el hash de Better Missiles.
- `src/test/java/local/cmi/core/WariumCompatibilityRegression.java`: agrega 38 aserciones deterministas sobre contratos de producción y límites de compatibilidad.
- Este informe.

El JAR de Better Missiles permanece fuera del repositorio, en el fixture privado de candidatos. La licencia declarada por el JAR es **All Rights Reserved**: no debe reempaquetarse ni redistribuirse a través de CMI. La dependencia es compile-only y no está incluida en el artefacto generado de CMI.

No se modificaron clases de producción, mixins, dependencias de terceros ni JAR originales. No se inició Minecraft ni se intervino KxCraft, PrismLauncher, el servidor, mundos o `main`.

## Artefactos y hashes

| Dependencia | Archivo | Tamaño | SHA-256 | Evidencia |
|---|---|---:|---|---|
| Warium CE 1.0.4 | `wariumce-1.0.4.jar` | 11,933,933 B | `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` | Verificación de dependencias, listado del JAR y `javap` |
| CBC Warium CE 1.2.0 | `cbcwariumce-1.2.0.jar` | Según fixture | `A1A6D1F972F61E2CD5BD1A78AA19A858964F9A26E97A238962552073921DE85B` | Referencia de Cycle 05.B |
| Create: Radars 5.1.3 | `create_radar-5.1.3-1.21.1.jar` | 5,736,688 B | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` | Fixture y verificador |
| Better Targeting 1.0.0.1 | `create-better-targeting-1.0.0.1.jar` | 417,729 B | `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55` | Fixture y verificador |
| Better Missiles 1.1.0-NEOFORGE | `more_missiles-1.1.0-NEOFORGE.jar` | 1,808,524 B | `F4D8F60C09F7F51910F024B33A25A71BBAA35B3EDBCCF5D4B81E45C7A987FE9` | Hash calculado sobre el adjunto y vuelto a comprobar sobre la copia del fixture; coincide exactamente con la autorización corregida |

Better Missiles declara `modId=more_missiles`, versión `1.1.0-NEOFORGE`, nombre “Warium: Better Missiles” y licencia “All Rights Reserved”. Su metadato declara NeoForge `[21.1.248,)`, Minecraft `[1.21.1]`, Warium CE `[1.0.3,)`, GeckoLib `[4.6.0,)`, Create `[6.0.10,)` y Create: Radars `[5.1.1,)` como dependencias opcionales donde corresponde. Las versiones fijadas en el fixture satisfacen esos rangos: NeoForge 21.1.265, Minecraft 1.21.1, Warium CE 1.0.4, GeckoLib 4.9.3, Create 6.0.10 y Create: Radars 5.1.3.

El verificador termina con **13 dependencias fijadas**. El hash de Better Missiles está en `dependency-hashes.properties`; el archivo se localiza solo en `candidate-jars` del fixture, no en KxCraft ni en este repositorio.

## Matriz de compatibilidad — Warium CE

La matriz refleja las clases y rutas del JAR exacto inspeccionado. La presencia de una clase o una firma no prueba el funcionamiento jugable.

| Familia | Clases/ruta nativa observada | Integración CMI acreditada | Estado |
|---|---|---|---|
| Radar Spear | `RadarSpearMissileHardpointBlockEntity`, `RadarSpearMissileProjectileEntity`, `HardpointReloadProcedure`; inventario y carga/guardado propios | Controles CMI existentes de perfil/estado y automatización condicionada; Data Link nativo selecciona el radar y CMI conserva una referencia física individual, validada nuevamente contra red, emisor, controlador y propietario | Integración existente; runtime pendiente |
| Hardpoint vacío | `EmptyMissileHardpointBlockEntity`; forma vacía del mismo ciclo de recarga | Puede conservar los datos transferidos del Radar Spear cargado; no dispara por ser el bloque vacío | Continuidad estructural de NBT; runtime pendiente |
| Fire Spear | `FireSpearMissileHardpointBlockEntity`, `FireSpearRocketProjectileEntity`, `FireSpearFlightProcedure` | El ID de proyectil aparece en la clasificación existente, pero no hay control CMI ni captura de propietario específica demostrada | Sin integración específica |
| Seeker Spear | `SeekerSpearMissileHardpointBlockEntity`, `SeekerSpearMissileProjectileEntity`, `SeekerSpearFlightProcedure` | El ID de proyectil aparece en la clasificación existente; no se acredita control CMI del seeker | Sin integración específica |
| Strike Spear | `StrikeSpearMissileHardpointBlockEntity`, `StrikeSpearProjectileEntity`, `StrikeSpearFlightProcedure` | No está en la allowlist actual de proyectiles reconocidos por `CombatServices` | Sin integración; permanece bloqueado |
| Otros seekers/lanzadores | `OrdinanceIRSeekerHeadBlock`, `OrdinanceSARHSeekerBlock`, `SmokeLauncherBlock` y procedimientos propios | No se infiere compatibilidad por superclase y no se encontró adaptador CMI específico | Sin integración demostrada |
| CIWS nativo | Registro `CrustyChunksModEntities.CIWS`, clase `CIWSEntity`, procedimientos de IA/disparo | No es la montura compacta CBC/Neo Warfare administrada por `CiwsCoordinator`; no hay adaptador Warium acreditado | Nativo de Warium |
| Rotary Auto Cannon | `RotaryAutoCannonBlockEntity`, `RACFireScriptProcedure` | Sin integración de control Warium. `WariumLoadout` no tiene consumidor de producción y corresponde a Shupapium/CBC, no a este cañón | Sin integración demostrada |

Se inspeccionaron **cinco** BlockEntity de hardpoint cargado/vacío: Radar, Empty, Fire, Seeker y Strike. El menú genérico de Radar Spear no se considera interfaz de configuración: su `createMenu()` produce un `ChestMenu` sin conectar funcionalmente el contenedor de la BlockEntity. La recarga original utiliza interacción de mano vacía; el control CMI ya existente usa la llave inglesa.

### Propiedad, persistencia y transición de hardpoints

El bytecode de la recarga guarda con `BlockEntity.saveWithFullMetadata(provider)`, sustituye el bloque y restaura con `loadWithComponents(tag, provider)`. Esto intenta transferir el compuesto completo, incluido `NeoForgeData`. Se conserva así la estructura serializada real de NeoForge y no se extraen arbitrariamente campos de raíz como autoridad.

Las rutas contienen excepciones capturadas alrededor de la carga. La inspección acredita el intento de transferencia, pero no que toda transición termine correctamente en runtime. CMI falla cerrado si la nueva BlockEntity no devuelve propiedad o vínculo coherentes.

`LandComponentOwnership` y `NativeConfigurationService` resuelven la identidad desde la BlockEntity actual. La captura autenticada durante colocación solo cubre Radar Spear y Empty Missile Hardpoint, después de confirmar la colocación. No se usan reclamaciones posicionales aisladas ni coordenadas históricas para reasignar propiedad. Los demás hardpoints Warium no están en esa allowlist.

El vínculo de Radar Spear vuelve a validar consumidor, controlador, radar/emisor y propietarios en la red viva de Create: Radars 5.1.3. No carga chunks, no elige un radar arbitrariamente en una red múltiple y no convierte al hardpoint en endpoint nativo. La ejecución de consumidores Sable continúa bloqueada.

## Inventario de Better Missiles 1.1.0-NEOFORGE

La inspección estática de `more_missiles-1.1.0-NEOFORGE.jar` (`jar tf`, metadatos y `javap`) encontró:

- Hardpoints registrados: `dark_wing_hardpoint`, `wing_hardpoint`, `empty_wingtip_missile_hardpoint`, `external_hunter_spear_missile_hardpoint`, `starboard_internal_infrared_hardpoint` y `starboard_internal_medium_missile_hardpoint`. Se usan `HardpointBlockEntity`, `HunterHardpointBlockEntity`, `InternalHardpointBlockEntity` y `WingtipHardpointBlockEntity`; Wingtip es una familia distinta, no una subclase de `HardpointBlockEntity`.
- Integración opcional original con Create: Radars: `RadarControlNodeBlockEntity`, `RadarControlNodeMenu`, `RadarControlNodeScreen`, `RadarToolkitItem`, `CreateRadarsCompat` y `RcnLinkReceiver`. El nodo es un `SmartBlockEntity`/`MenuProvider`, crea el menú original de Create `GhostItemMenu` y registra cinco comportamientos de enlace (`channelUp`, `channelDown`, `trigger`, `targetUp`, `targetDown`). Su menú valida que la BlockEntity siga presente e idéntica y que el jugador esté dentro de ocho bloques.
- El `RadarToolkitItem` ofrece interacción y selección nativas. Persiste coordenadas físicas de `ControlPos` o `RadarPos` y el canal; no persiste la identidad de red nativa de Create: Radars. El nodo resuelve la posición a una BlockEntity cargada `IRadar` y consume sus tracks Sable. No ofrece a CMI una identidad de red multi-radar ni propiedad autenticada.
- Los hardpoints guardan `ControlPos` y `Channel`; los internos además conservan `RadarMissiles`, `LockedShip`, `LockedTarget` y `LockedAt`. No se encontró una identidad de propietario de jugador en la clase base. CMI no captura ni autoriza estos componentes en este subciclo.
- El JAR registra `more_missiles:hunter_spear_missile`; `HunterSpearMissileEntity` deriva de `AbstractArrow` y de `Projectile`. Su lanzamiento guarda `TargetShip`, `LauncherShip`, `LastTargetX/Y/Z` y estado del seeker. Los UUID de ship no son UUID autenticados de jugador ni prueban por sí mismos la autoría del disparo. No se encontró una ruta nativa de lanzamiento conectada a los escritores de atribución de CMI. Por tanto, sin atribución completa de CMI el proyectil no obtiene reconocimiento ni autorización; aun con atribución genérica completa, la política de neutralización permanece cerrada para ese ID.
- Better Missiles crea y administra sus propios tickets de chunks predictivos durante el vuelo (`TicketController.forceChunk` en posiciones estimadas de 0 a 5 pasos de velocidad), retirándolos al quedar obsoletos y al eliminar la entidad. Es comportamiento original del mod, no añadido por CMI. Su impacto operativo requiere prueba runtime; CMI no lo cambia.
- No se encontraron tags térmicos ni recursos de temperatura en el JAR. Los tracks Sable no constituyen evidencia de calor. La integración térmica Sable y la retirada de `/cmi heat` siguen asignadas a Cycle 09.

CMI no integra los nodos, hardpoints ni el Hunter Spear de Better Missiles en su control militar. Sus identidades de propietario y disparo no están acreditadas por CMI; no se les concede autoridad por estar vinculados a una red o por su UUID Sable.

## Redes, territorio, neutralización y calor

- Warium CE no contiene recursos `data/wariumce/tags/entity_type/*.json` en el artefacto inspeccionado. CBC Warium CE 1.2.0 incluye `data/shupapium/tags/entity_type/warm.json` (`shupapium:warm`), una etiqueta estática de tipos de entidades utilizada por CBC Warium. No es una medición dinámica de temperatura y no prueba temperatura de plataformas Sable.
- La heurística genérica de CMI `LivingEntity && !fireImmune` tampoco representa un sensor Warium. No se creó una simulación térmica ni se marcaron automáticamente aeronaves como calientes.
- Los seis IDs Warium ya reconocidos por `CombatServices` son `fire_spear_rocket_projectile`, `radar_spear_missile_projectile`, `seeker_spear_missile_projectile`, `large_rocket`, `cluster_rocket` e `ir_missile`. `strike_spear_projectile` sigue fuera de esa clasificación. Reconocimiento, atribución, autorización y neutralización son decisiones separadas.
- Los mixins de CMI encontrados para Warium son localizados a las rutas de Radar Spear. No se modificaron. Las rutas estructurales generalizadas y la integración de otros daños Warium siguen pendientes de Cycle 06.C.
- No se habilitó ejecución Sable, soporte multi-radar ni ningún permiso nuevo de combate, daño estructural o neutralización.

## Pruebas y validación

Validado con Java 21.0.11 y el fixture aislado:

- `verifyDependencies --offline`: **PASS**, 13 hashes fijados, incluyendo Better Missiles.
- `wariumCompatibilityRegression`: **PASS**, 38 aserciones.
- `clean build --offline`: **PASS**.
- `check --offline`: **PASS**, las 31 suites de regresión terminaron correctamente.
- `git diff --check`: **PASS** antes del cierre documental; debe repetirse sobre este informe final antes del commit.

Resultado individual de las 31 suites ejecutadas por `check`:

| Suite | Resultado |
|---|---|
| `automaticWeaponIntegrationRegression` | PASS |
| `betterTargetingIntegrationRegression` | PASS |
| `cbcCompatibilityRegression` | PASS |
| `ciwsCoordinationRegression` | PASS |
| `ciwsMotionRegression` | PASS |
| `ciwsPolicyRegression` | PASS |
| `ftbDiplomacyIntegrationRegression` | PASS |
| `ftbDiplomacyRegression` | PASS |
| `ftbOperationalPolicyRegression` | PASS |
| `ftbTerritoryRegression` | PASS |
| `geometryIntersectionRegression` | PASS |
| `guidanceModeRegression` | PASS |
| `guidedMunitionsIntegrationRegression` | PASS |
| `managedGuidanceNbtRegression` | PASS |
| `mountedBlockReferenceRegression` | PASS |
| `nativeConfigurationRegression` | PASS |
| `nativeControlsIntegrationRegression` | PASS |
| `operationalCoreRegression` | PASS |
| `projectExplosiveCompatibilityRegression` | PASS |
| `projectExplosiveInterceptionRegression` | PASS |
| `projectExplosivePermitRegression` | PASS |
| `radarSpearBlastGeometryRegression` | PASS |
| `radarSpearImpactRegression` | PASS |
| `radarSpearLockRegression` | PASS |
| `radarSpearModeRegression` | PASS |
| `radarSpearStructuralRegression` | PASS |
| `sableOwnershipAdapterRegression` | PASS |
| `safetyPerformanceRegression` | PASS |
| `shipOwnershipRegression` | PASS |
| `shotContextRegression` | PASS |
| `wariumCompatibilityRegression` | PASS (38 assertions) |

El JAR compilado `build/libs/create-military-integration-0.1.0-dev.jar` mide **482,387 bytes** y su SHA-256 es `DC583BCEC2FE43202A5735B9E34845F971A3D3BC808465EBC769C29427B17FAE`. La inspección del contenido confirma que no empaqueta las clases de Better Missiles.

## Límites y trabajo posterior

La inspección de clases, manifiestos, firmas y bytecode es estática. Las regresiones ejecutan contratos deterministas de CMI, no Minecraft ni los menús reales. Siguen pendientes validaciones runtime de recarga de hardpoints y restauración de `NeoForgeData`, menú y herramienta de Better Missiles, asociación de radares y tracks, tickets predictivos de chunks, disparo y atribución real, comportamiento de todas las familias Warium y protección estructural de sus rutas.

06.A no habilita esas funciones ni acredita su operación en partida. Cualquier adaptación de control de Better Missiles requiere especificación y autorización posterior; el trabajo de 06.B no se inició.

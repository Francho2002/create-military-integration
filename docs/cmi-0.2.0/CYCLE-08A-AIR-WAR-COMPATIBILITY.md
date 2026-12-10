# Ciclo 08.A — Compatibilidad y contratos nativos de Create: The Air War

## Dictamen y alcance

Auditoría estática del artefacto exacto `create_the_air_wars-5.00.jar`, sin modificaciones de producción. Se documentan los contratos nativos necesarios para decidir las integraciones acotadas de 08.B y 08.C; una clase registrada, un descriptor compatible o una prueba de bytecode no acredita funcionamiento dentro de Minecraft.

La auditoría se efectuó sobre la baseline `b501bc8c732264abe9954fa0512c3a62afd298ab`. El artefacto aislado tiene 21.313.903 bytes y SHA-256 `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C`. La huella local coincide con la autorizada. El JAR se conserva únicamente en el fixture de verificación: no se añadió a las dependencias de producción, al manifiesto/hash obligatorio ni al empaquetado de CMI.

No se inició Minecraft ni se cambió el checkout, la instalación, PrismLauncher, el servidor o los mundos de KxCraft. No se modificaron los JAR originales. Se mantuvieron las 13 dependencias obligatorias y las 33 suites existentes.

## Artefacto y compatibilidad declarada

`META-INF/neoforge.mods.toml` identifica `create_the_air_wars`, versión `5.00`. Declara NeoForge `[21.1.219,)`, Minecraft `[1.21.1,1.22)`, Create `[6.0.0,)` y Aeronautics `[1.0.0,)`. El fixture objetivo contiene Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10, Aeronautics 1.3.2 y el parche Aeronautics 1.1.0; son compatibles con los rangos declarados en metadatos.

La inspección de clases encuentra referencias directas a Sable en Air War aunque Sable no esté declarado en esos metadatos. El fixture usa Sable 2.0.6. Esto acredita disponibilidad estática de clases, no el ABI completo en ejecución ni compatibilidad jugable. Air War tampoco se convierte por ello en dependencia obligatoria de CMI.

## Catálogo de componentes y entidades

Los registros se contrastaron con los inicializadores de `CreateTheAirWarsModBlocks`, `CreateTheAirWarsModBlockEntities` y `CreateTheAirWarsModEntities` del JAR exacto.

| Registro | Implementación observada | Contrato relevante |
|---|---|---|
| `create_the_air_wars:anti_aircraft_launcher` | `AntiAircraftLauncherBlock` / `AntiAircraftLauncherBlockEntity` | Montura antiaérea de Create con menú/pantalla propios, filtros de tipos y categorías, cooldown, búsqueda de objetivos y selección de blancos de subniveles Sable. |
| `create_the_air_wars:rocket_data_link` | `RocketDataLinkBlock` / `RocketDataLinkBlockEntity` | Controlador que guarda posiciones de motores; herramienta y paquetes originales realizan selección, arranque, parada y retirada de posiciones. No es una red de sensores. |
| `create_the_air_wars:rocket_engine` | `RocketEngineBlock` / `RocketEngineBlockEntity` | Motor con estado/combustible/empuje; implementa interfaces de propulsor de Sable. |
| Otros bloques registrados | Incluyen `machinegun`, `minigun`, `aim9x`, `aim9xactive`, `tomahawk`, `kh101`, `vihr`, `x25ml`, `fab_1500`, `fab_3000` y sus bloques de apoyo | El registro no basta para acreditar compatibilidad con selección, autorización, atribución o neutralización CMI. |
| BlockEntities registrados | Incluyen `computer`, `kh101`, `tomahawk`, `machinegun`, `minigun`, `test`, `camera`, `monitor`, `vihr`, `fab_1500`, `x25ml`, `heattrap`, `gyro_stabilizer`, `launcher_crash`, `aim9x`, `rocket_engine`, `rocket_data_link` y `anti_aircraft_launcher` | Deben auditarse por sus contratos propios; no se infiere propiedad de una superclase compartida. |

| ID de entidad | Clase del registro observado | Naturaleza / límite de esta auditoría |
|---|---|---|
| `machinegun_shell` | `MachinegunShellEntity` | Entidad de munición. |
| `sc_250` | `GvrdcrcdEntity` | Munición registrada. |
| `rim_7` | `Rim7actvbultEntity` | Proyectil misil. |
| `aim9x` | `Aim9xbultEntity` | Proyectil misil. |
| `nine_k_119m` | `Ninek119mactvbultEntity` | Proyectil misil. |
| `c_25a` | `C25actvbultEntity` | Proyectil. |
| `m_24` | `M24bultEntity` | Proyectil. |
| `tomahawk` | `TomahawkbultEntity` | Proyectil misil. |
| `cannon_shell` | `BgghEntity` | Munición de cañón. |
| `fab_3000` | `Fab3000trueEntity` | Munición explosiva. |
| `auxiliary_projectile` | `AstrkEntity` | Entidad auxiliar; no promover automáticamente a objetivo militar. |
| `heattrap_flare` | `HeattrapFlareEntity` | Señuelo/entidad auxiliar. |
| `vihr` | `VihrRocketEntity` | Proyectil misil. |
| `fab_1500` | `Fab1500Entity` | Munición; hereda de `Fab3000trueEntity`, lo cual no acredita compatibilidad por sí solo. |
| `kh101` | `Kh101Entity` | Munición; hereda de `X25mlEntity`, lo cual no acredita compatibilidad por sí solo. |
| `x25ml` | `X25mlEntity` | Proyectil. |
| `c75` | `C75RocketEntity` | Cohete producido por la ruta del antiaéreo; la ruta inspeccionada no establece propietario de lanzamiento mediante `setOwner`. |
| `fpv_drone` | `FpvDroneEntity` | Entidad que extiende `Entity`, no `Projectile`; declara `setOwner(UUID)`, sin que la búsqueda de las rutas auditadas demostrara una llamada de atribución desde el lanzador antiaéreo. |

La tabla refleja registros y tipos, no un catálogo de entidades que CMI puede adquirir, atacar o neutralizar. Las exclusiones actuales de auxiliares y la política de neutralización se mantienen.

## Propiedad y persistencia

| Componente/ruta | Propiedad y datos nativos | Estado frente a CMI |
|---|---|---|
| Antiaéreo | En la clase inspeccionada se persisten `Rockets`, `IsBlacklist` y `Targets`; el comportamiento Create persiste `detectionAngleBehaviour`. No se observó un campo de propietario nativo. | Las listas son filtros de clase/ID/categoría (incluyen categorías como `aeronautics`, `projectiles`, `players` y nombres de jugadores), no diplomacia de FTB Teams. CMI no cuenta hoy con un adaptador de propietario para esta montura. |
| Rocket Data Link | `LinkedEngines` persiste posiciones X/Y/Z. La herramienta guarda `SelectedEngines` en `ItemStack` mediante `DataComponents.CUSTOM_DATA`, también como coordenadas. | No persiste dimensión, UUID/identidad del endpoint ni una identidad estable de BlockEntity. Una posición puede resolver después a un componente reemplazado; no es autoridad de propiedad. |
| Motor | BE nativo con estado operativo, combustible y empuje; no se observó campo de propietario en la clase auditada. | No es propietario por estar en un chunk reclamado. La propiedad del terreno no equivale a la propiedad del componente. |
| Proyectiles | Hay rutas que consumen `getOwner`; la búsqueda de la ruta `AntiAircraftLauncherBlockEntity.launchRocket` no mostró `setOwner`. Algunos proyectiles son `AbstractArrow`; `FpvDroneEntity` no lo es. | Procedencia y autoría quedan indeterminadas cuando la ruta no aporta evidencia. No reconstruirlas desde posición, destino, montura actual o entidad secundaria. |
| Subniveles | Air War enumera subniveles Sable y emplea helpers de lanzamiento/objetivo y transformación. | Sable Cleanup sigue siendo la autoridad exclusiva de propiedad. Las coordenadas físicas y las de plot no son intercambiables; no se habilita actuación Sable nueva. |

Las transiciones internas de registro, desmontaje y persistencia deben validarse en runtime para demostrar que no mezclan el estado de un componente sustituido. Esta auditoría no autoriza recuperar una propiedad a partir de coordenadas históricas.

## Interfaces, paquetes y acceso

### Antiaéreo

La interacción del bloque abre la interfaz original `AntiAircraftLauncherMenu` / `AntiAircraftLauncherScreen`. El paquete `AntiAircraftLauncherUpdatePacket` transporta `(BlockPos, boolean, List<String>)`. El handler toma el jugador de la conexión y su nivel actual, resuelve la posición enviada, comprueba que allí siga el tipo `AntiAircraftLauncherBlockEntity` y después reemplaza el modo de lista y los objetivos y marca el BE para sincronización.

En el handler inspeccionado no aparece una verificación explícita de propietario, distancia al componente ni identidad de la instancia de menú asociada a la solicitud. El uso del jugador autenticado de la conexión no acredita propiedad. El método `stillValid`/menú original no guarda un propietario; no se afirma que el paquete de actualización revalide rango o autorización. Es un hallazgo estático para 08.B, no una demostración de explotación ni prueba de red en runtime. Las listas y el ángulo configurable no deben poder conceder autoridad CMI.

### Rocket Data Link

`RocketDataLinkItem` recoge posiciones de motores cargados y mantiene la selección temporal en el `ItemStack`. El paquete `RocketDataLinkPacket` tiene acciones `START_ALL`, `STOP_ALL` y `REMOVE_ENGINE`, y contiene posición del controlador, acción y posición objetivo. El handler usa el jugador autenticado y su nivel actual, comprueba el tipo del BE controlador y aplica la acción sobre motores buscados por las posiciones almacenadas. No se observó validación explícita de propietario o distancia de uso para esas mutaciones. No se carga un chunk para la consulta descrita.

Este contrato es un enlace de actuación por posiciones de motores dentro del `Level`, no una red de sensores, contactos o tracks como Create: Radars. No se debe conectarlo a `NativeRadarNetworkBinding`. Sus referencias persistentes tampoco prueban identidad del consumidor ni propiedad vigente; 08.B deberá mantener fail-closed donde la continuidad no pueda acreditarse.

## Diplomacia y clasificación

FTB Teams continúa como autoridad diplomática de CMI. No se observó equivalencia entre los filtros del antiaéreo y una relación de equipo: sus allow/deny lists seleccionan tipos/categorías, y pueden incluir nombres de jugadores. Por ello:

- Una inclusión en lista nativa no concede permiso para atacar a FRIEND, neutral, tercero o identidad UNKNOWN.
- Una exclusión nativa puede seguir reduciendo candidatos, pero no reemplaza `OperationalCore`/`CombatServices`.
- Las decisiones efectivas deben revalidarse con identidad actual; para Sable, usar exclusivamente identidad acreditada de Sable Cleanup.
- No convertir filtros en declaraciones persistentes ni sincronizarlos hacia FTB Teams.
- En caso de conflicto entre evidencia nativa y CMI, no ampliar autoridad; identidad desconocida o contradictoria permanece restringida.

La propuesta acotada para 08.B es integrar el selector nativo como filtro adicional y aplicar autorización final CMI justo antes de la actuación. El control/targeting original se conserva para componentes que no reciban integración acreditada.

## Procedencia y efectos territoriales

La inspección confirma que `ExplosionUtils.safeExplode(Level, ...)` llega a `Level.explode`, mientras que otras rutas de explosión/impacto contienen operaciones directas `Level.setBlock` y `Level.destroyBlock`, creación de entidades secundarias (`addFreshEntity`) y efectos/daño propios. No todos los efectos pasan necesariamente por la misma ruta convencional. `C75RocketEntity` también tiene una ruta de daño directo a objetivo. Que una clase herede de `AbstractArrow` o tenga un perfil de explosión no la integra automáticamente con reconocimiento o neutralización CMI.

| Efecto | Ruta/cobertura estática observada | Estado de integración CMI |
|---|---|---|
| Explosión convencional | Llamadas a `Level.explode`; candidata a los eventos estándar de NeoForge. | No hay adaptador Air War de producción. Orden y cobertura efectiva respecto de FTB Chunks/MineColonies requieren QA; no se declara protegida por CMI en este ciclo. |
| Cráter y modificación directa | Llamadas de utilidades/procedimientos a `setBlock` / `destroyBlock`. | No se acredita cobertura del evento convencional. Pendiente de puntos localizados en 08.C; no añadir hook global. |
| Daño/efectos a entidades | Rutas propias, incluida la de C75. | Sin autorización/procedencia CMI Air War; no cambiar efectos ni aplicar neutralización nueva. |
| Entidades secundarias y auxiliares | Varios procedimientos añaden entidades nuevas y hay tipos de señuelo/auxiliares. | No heredan autoría ni permiso automáticamente. Mantener exclusiones y resolver por contrato en 08.C. |
| Trabajo diferido/limpieza | Hay registries/tickets y mixins de ciclo de vida propios. | No se midió runtime ni se acreditó que callbacks compartan contexto de autorización; no reutilizar un permiso temporal después del tick/operación. |
| Efectos ambientales | No toda ruta que altera entidades representa combate. | Sin clasificar globalmente por ID/nombre; preservar mecánicas legítimas hasta que procedencia concreta se acredite. |

La ausencia de autoría no crea una excepción a las protecciones. Tampoco se reconstruye autoría a partir de ubicación, objetivo, proximidad, propiedad actual de la plataforma ni entidad secundaria. Las protecciones nativas del servidor y las independientes (incluida MineColonies) se conservan; su interacción y orden efectivo necesitan QA runtime.

## Sable, Aeronautics y transformaciones

El bytecode de Air War referencia `ServerSubLevelContainer.getContainer(ServerLevel)` con descriptor `(Lnet/minecraft/server/level/ServerLevel;)Ldev/ryanhcode/sable/api/sublevel/ServerSubLevelContainer;`, `getAllSubLevels()`, `ServerSubLevel.isRemoved()`, `getUniqueId()`, `BlockEntityPropeller` y `BlockEntitySubLevelPropellerActor`. Esos símbolos existen en el JAR fijado de Sable 2.0.6; la enumeración exacta de subniveles y las transformaciones de `ProjectileLaunchHelper`, `Aim9xTargetingHelper` y `SableCoordinateHelper` son contratos estáticos, no validación funcional de la combinación.

Los helpers distinguen posiciones/direcciones mundo y subnivel, pero hace falta verificar en runtime su uso desde lanzamiento, colisión y objetivo, así como el ciclo de vida de BEs montados. Una posición de plot indeterminada no debe convertirse en territorio libre ni servir para permiso. Sable Cleanup permanece como única autoridad de propiedad; este ciclo no habilita nuevas acciones sobre Sable.

## Ciclo de vida y rendimiento

Air War mantiene `hi.util.ActiveOrdnance` como registros de entidades por `ServerLevel`, con mantenimiento en eventos de entrada/salida y limpieza en `ServerStoppedEvent`. `hi.util.ProjectileChunkLoader` mantiene mapas de tickets por proyectil y compartidos, actualizados/liberados por eventos y mixins; el cierre del servidor libera y limpia esos estados. CMI no tiene hoy tareas, tickets ni integración Air War paralelos, de modo que no se añadió duplicación.

El antiaéreo realiza una búsqueda AABB acotada y una ruta también recorre los subniveles Sable. Su coste potencial depende del número de monturas, objetivos y subniveles; no se ejecutaron mediciones TPS ni se afirma una mejora de rendimiento. QA debe revisar liberación de tickets y registros al descargar entidad/dimensión, parada del servidor, múltiples lanzadores y callbacks. No se modificó la carga nativa de chunks.

## Matrices de estado y plan acotado

| Área | Resultado de 08.A | Siguiente paso acotado |
|---|---|---|
| Compatibilidad declarada | Rangos de Minecraft/NeoForge/Create/Aeronautics coinciden estáticamente con el fixture. La referencia directa no declarada a Sable queda señalada. | 08.B puede preparar adaptadores opcionales contra los artefactos fijados; comprobar presencia/ausencia de Air War y resolución de ABI sin runtime claims. |
| Propiedad/configuración terrestre | No hay adaptadores Air War en CMI y no se observó campo nativo owner para AA/RDL/motor. | 08.B definir operación tipada con identidad de componente y propietario acreditados; no reclamar desde primera interacción o terreno FTB. Donde no haya fuente válida, mantener funciones administrativas bloqueadas. |
| Listas antiaéreas | Filtros de tipo/categoría distintos de facción y diplomacia; permisos de escritura no acreditados en el handler. | Integrar como filtro restrictivo, sumar autorización CMI final y revisar paquete/menú autenticación, propietario, dimensión, distancia y BE actual. No cambiar hoy la semántica nativa. |
| Rocket Data Link | Enlace de control por posiciones persistidas, no radar; identidad estable de endpoints no acreditada. | No reutilizar redes de radar; conservar bloqueo de operaciones CMI que dependan de identidad/propiedad no resoluble. Auditar actualización de endpoints y reemplazos en 08.B. |
| Explosiones/efectos | Mezcla de `Level.explode`, mutaciones directas, daño y entidades secundarias. | 08.C identificar callsites exactos y proteger solo efectos militares acreditados, en el instante efectivo y sin hooks globales; no ampliar neutralización. |
| Sable | API pública fijada disponible; transformaciones y actuación no validadas en juego. | Mantener bloqueado lo que requiera identidad/posición física no demostrable; integración efectiva corresponde a Ciclo 09. |
| Rendimiento/carga | Registros y tickets originales ya existen; no se observa duplicado en CMI. | QA del ciclo 10; no alterar tickets, escanear mundo ni añadir tareas. |

## Regresiones y validación

Esta entrega no incorpora contratos de producción ni cambia código ejecutable; por eso no se añadió `AirWarCompatibilityRegression`. `clean build` y `check` ejecutaron satisfactoriamente las 33 suites existentes. La inspección de registros, bytecode, metadatos y descriptores acredita estructura estática solamente; no acredita handshake, permisos efectivos en red, aplicación de mixins, guiado, targeting, protección de explosiones ni rendimiento dentro de Minecraft.

| Verificación | Resultado |
|---|---|
| `verifyDependencies --offline` | PASS. Las 13 dependencias obligatorias fijadas se verificaron; Air War permaneció en el fixture opcional. |
| `clean build --offline` | PASS. Compilación y suites existentes correctas. |
| `check --offline` | PASS. Suites existentes correctas. |
| `git diff --check` | PASS. |
| `Verify-MixinTargets.ps1` | PASS: 286 clases objetivo y nombres de métodos de inyección presentes en los artefactos suministrados. El propio verificador advierte que no valida weaving runtime ni descriptores completos. |
| `Verify-ProjectExplosiveCompatibility.ps1` | PASS: 55 comprobaciones. |
| `Verify-ProjectExplosiveInterception.ps1` | PASS: 66 comprobaciones. Inspección estática; sin afirmación de runtime. |

El artefacto de CMI generado por el build es `create-military-integration-0.1.0-dev.jar`, 606.965 bytes, SHA-256 `5458F7706E897F7C1E6DCEC38995854B14A6793DA1C06343508509040648A04A`. No contiene Air War; esta entrega solo documenta contratos y compatibilidad.

## Limitaciones runtime y dictamen

**Dictamen 08.A: GO para cerrar la auditoría de compatibilidad estática; no es una declaración de integración funcional.** No hay adaptador de propiedad, autorización final ni protección de efectos Air War en producción. Los paquetes de actualización del antiaéreo y Rocket Data Link requieren una corrección localizada de autorización/identidad antes de usarse como controles administrativos CMI. La ruta del antiaéreo no acredita autoría nativa del cohete lanzado. La cobertura de modificaciones directas y efectos diferidos queda pendiente de 08.C. La verificación jugable, del orden de eventos, de operación de interfaces, carga de mixins, funcionamiento Sable/Aeronautics y limpieza real de tickets se reserva a QA/Ciclo 10.

No se inicia 08.B, 08.C ni el Ciclo 09 en esta entrega.

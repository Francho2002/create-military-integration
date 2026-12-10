# CMI 0.2.0 — Ciclo 10.A.1: Runtime Bootstrap Correction

**Dictamen: NO-GO para cerrar 10.A.1.** La corrección del contrato de Radars y los cuatro arranques de servidor aislados pasan. No se validaron los cuatro clientes ni la conexión y sincronización cliente-servidor; la política de red del entorno bloquea loopback y no se usaron credenciales. Además, los cuatro servidores informan errores no fatales al cargar cuatro recetas de Warium CE. No se modifica esa dependencia en este ciclo.

## Alcance y artefacto

- Rama: `develop/cmi-0.2.0`; baseline: `da8e07ee5ce36d282bcd9b971077801b68e3da89`.
- Dependencias: se mantienen las 13 obligatorias y sus hashes aprobados. `verifyDependencies --offline` las valida; el inventario íntegro de hashes y las transitivas permanecen en [el informe 10.A](CYCLE-10A-RUNTIME-BOOTSTRAP.md). Project: Explosive, Air War y Aeronautics se usaron solo en los perfiles opcionales, con los hashes auditados allí.
- Java: Microsoft OpenJDK 21.0.11; Minecraft 1.21.1; NeoForge 21.1.265. El laboratorio usó directorios separados para mods, configuración, logs y mundos descartables. No se modificaron KxCraft, PrismLauncher, instancias ni mundos de producción.
- CMI conserva `0.1.0-dev`; el artefacto corregido se compiló localmente como `create-military-integration-0.1.0-dev.jar`, **699.381 bytes**, SHA-256 `C45193F5022D527EBB2B82ECCDBBAA73D8233A1E8D3F1F914EA23E4296803F9E`.
- El JAR corregido no contiene `FireControllerPersistenceMixin` ni una entrada correspondiente en `cmi.mixins.json`. El artefacto es local de laboratorio; no se publica ni instala en producción.

## Corrección de Radars 5.1.3

Se verificó el JAR `create_radar-5.1.3-1.21.1.jar`, SHA-256 `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25`, mediante inspección de bytecode. `FireControllerBlockEntity.write` invoca `SmartBlockEntity.write`; la invocación a `SmartBlockEntity.read` pertenece al método `read`. El desvío del mixin correspondía a una versión histórica y el destino que corregía ya no existe en el artefacto fijado.

Se eliminó `FireControllerPersistenceMixin.java` y su registro. No se añadió un redirect sustituto ni se relajó el selector. La persistencia nativa de Radars 5.1.3 queda intacta.

## Verificación de contratos de mixins

Se añadió `tools/Verify-MixinContracts.ps1` como complemento de `Verify-MixinTargets.ps1`. Comprueba selectores y descriptores resolubles, llamadas `INVOKE` y accesos `FIELD` con ordinales, tipos y aridad de handlers, contratos de `WrapMethod`/`WrapOperation`, `CallbackInfo`/`Operation`, `@Local`, Accessors e Invokers. También rechaza `require=0` y `expect=0` y contiene una regresión sintética: un callsite obligatorio ausente en todos los métodos objetivo falla, mientras que un selector de varios métodos pasa si el callsite requerido aparece en uno de ellos.

La inspección estática no simula weaving. La ejecución final informa **2 casos no resolubles estáticamente**, ambos handlers `Inject` con coerción o tipos mapeados (`airwar.AntiAircraftTargetAuthorizationMixin.cmi$keepSableTargetingClosed` y `airwar.AntiAircraftUpdateAuthorizationMixin.cmi$authorizeUpdate`). Se mantienen como pendientes de validación por weaving runtime; no se presentan como verificados.

## Reparación del runner cliente

El intento documentado en 10.A no resolvía el mod base `minecraft`. Se contrastaron los metadatos de lanzamiento de Minecraft 1.21.1 y NeoForge 21.1.265: herencia de versión, `BootstrapLauncher`, argumentos de juego/JVM, classpath y module path. El JAR de Minecraft medido fue **26.836.906 bytes**, SHA-1 `30C73B1C5DA787909B2F73340419FDF13B9DEF88`. Los **3.913** objetos del índice de assets 17 se verificaron por tamaño y SHA-1, **829.127.223 bytes** en total.

Se preparó en el laboratorio un overlay aislado de bibliotecas seleccionadas para Windows: **106** rutas de artefactos/clasificadores comprobadas, **17** satisfechas desde copias locales con hash coincidente, **0** ausentes y **0** discrepancias. No se alteró PrismLauncher ni su árbol de bibliotecas. Esto acredita la disponibilidad estática de archivos, no que el cliente haya arrancado.

**Cliente A–D: NOT TESTED.** No se inició un cliente sin una sesión autenticada disponible; no se usaron credenciales personales, autenticación simulada ni una declaración de llegada al menú. La matriz tampoco llegó a una conexión cliente-servidor.

## Arranques dedicados

Se usó el mismo JAR CMI corregido en los cuatro perfiles aislados, con mundo descartable, loopback y un puerto independiente. Cada perfil alcanzó `Done`, cargó/guardó sus dimensiones y recibió una detención normal. El perfil A volvió a arrancar el mismo mundo y también se detuvo normalmente.

| Perfil | Opcionales | Servidor | Resultado registrado |
|---|---|---|---|
| A | Sin Project: Explosive ni Air War | PASS parcial | Primer arranque `Done (6.838s)`; segundo arranque del mismo mundo `Done (2.370s)`; detención y guardado limpios. |
| B | Project: Explosive | PASS parcial | `Done (6.162s)`; detención y guardado limpios. |
| C | Air War y Aeronautics | PASS parcial | `Done (5.125s)`; detención y guardado limpios. |
| D | Project: Explosive, Air War y Aeronautics | PASS parcial | `Done (5.308s)`; detención y guardado limpios. |

Los tiempos entre inicio de ModLauncher y `Done` fueron aproximadamente 24,1 s en el segundo arranque de A y 27,5–28,1 s en B–D, medidos en los logs de este equipo; no son una comparación de rendimiento.

### Hallazgos runtime

- En A–D no se encontró `MixinApplyError`, `InvalidInjectionException`, `InvalidMixinException` ni `InjectionError`. Los logs de B/D muestran los destinos opcionales de Project: Explosive y los de C/D los de Air War; esto acredita carga del servidor y aplicación observada de esos mixins, no ejecución de cada handler.
- Cada perfil registró cuatro errores de parseo de recetas de Warium CE: `create_steel_pressing`, `create_aluminum_press`, `create_gear_pressing` y `create_bent_component`. El primero informa que el ingrediente `{"item":"wariumce:steelplate"}` no coincide con el formato esperado (`amount`/`id` o `Compat`). Son errores de datos de receta de Warium, no fallos de arranque de CMI; esas recetas no quedaron cargadas. Se preservan los logs para análisis separado.
- Se observó una línea informativa de Mixin sobre Fernflower ausente al exportar clases para depuración y advertencias de clases opcionales ausentes. Ninguna impidió llegar a `Done`; no se ocultan ni se cuentan como aplicación satisfactoria de destinos.
- La compilación asignó `-Xms3G/-Xmx6G`. Las muestras de working set disponibles rondaron 3,0–3,3 GB; no equivalen a heap usado medido. No se midieron TPS/MSPT, tiempo de conexión ni rendimiento en juego.

## Aislamiento, persistencia y comandos

El laboratorio mantuvo carpetas y puertos separados y `server-ip=127.0.0.1`, `online-mode=false` solo para el mundo descartable local. La política del entorno Codex inspeccionada bloquea egreso y loopback TCP/UDP (`codex_sandbox_offline_block_outbound`, `codex_sandbox_offline_block_loopback_tcp/udp`). No se alteraron reglas de firewall del equipo. El servidor pudo escuchar localmente; el bloqueo saliente de loopback impidió acreditar una conexión del cliente.

Los cuatro logs acreditan el arranque del servidor y el guardado/cierre del mundo. A tuvo un segundo arranque satisfactorio del mismo mundo. No se afirma sincronización cliente-servidor ni persistencia completa de interacciones. La ausencia de comandos propios se verificó en el registro fuente/compilado y las regresiones; la enumeración visual desde cliente queda NOT TESTED.

## Validación

- `verifyDependencies --offline`: **PASS**, hashes de las 13 dependencias obligatorias.
- `clean build --offline`: **PASS**, Java 21; el artefacto resultante es el identificado arriba.
- `check --offline`: **PASS**, las 35 suites existentes.
- `git diff --check`: **PASS** sobre los cambios preparados para la entrega.
- `Verify-MixinTargets.ps1`: **PASS**, 297 clases objetivo y nombres de métodos declarados; no certifica descriptores ni weaving completo.
- `Verify-SableBytecode.ps1`: **PASS**, firmas y conversiones estáticas de Sable.
- `Verify-SableMountedSystems.ps1`: **PASS**, propiedad actual, identidad, sustitución y bloqueos montados estáticos.
- `Verify-ProjectExplosiveCompatibility.ps1`: **PASS**, 55 comprobaciones y 0 fallos.
- `Verify-ProjectExplosiveInterception.ps1`: **PASS**, 66 comprobaciones y 0 fallos.
- `Verify-MixinContracts.ps1`: **PASS** en los contratos estáticamente resolubles; auto-regresión de callsite obligatorio incluida. Resultado: 385 comprobaciones de selector/miembro, 220 callsites `INVOKE`/`FIELD` y ordinales, 366 firmas de handlers coincidentes; 2 handlers Air War quedan explícitamente sin resolver estáticamente y requieren weaving runtime.

`check --offline` ejecutó **35 tareas de regresión**; todas pasaron. Los verificadores estáticos no sustituyen el weaving runtime ni las pruebas funcionales en Minecraft.

Los logs completos, mundos descartables y JAR de terceros se conservan solo en el fixture temporal y no se agregan al repositorio. El directorio `logs/` preexistente del checkout se preserva y se excluye del commit.

## Dictamen y siguiente paso

**NO-GO para cerrar 10.A.1.** La corrección de Radars y los cuatro arranques dedicados están acreditados, pero clientes A–D, conexión/sincronización, interacción de cliente y su segundo arranque siguen NOT TESTED. El parseo fallido de cuatro recetas de Warium queda registrado como limitación independiente que requiere decisión/seguimiento, no como cambio autorizado de dependencia. No se inicia 10.B ni se instala CMI en KxCraft.

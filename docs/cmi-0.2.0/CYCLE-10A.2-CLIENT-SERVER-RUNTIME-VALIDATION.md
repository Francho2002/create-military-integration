# CMI 0.2.0 — Ciclo 10.A.2: Client–Server Runtime Validation

**Dictamen: NO-GO para cerrar 10.A.2.** Los cuatro servidores dedicados arrancan con el artefacto aprobado, cargan y guardan mundos descartables, muestran el help runtime sin comandos de CMI y vuelven a arrancar. En C y D se aplican en runtime los dos mixins pendientes de Air War. El cliente, la autenticación, las conexiones y la pantalla de FTB Teams quedan bloqueados porque no hay una sesión autenticada disponible y el instalador aislado no encuentra un perfil de launcher. No se simuló autenticación. No se inicia 10.B.

## Alcance y evidencia

- Rama objetivo: `develop/cmi-0.2.0`.
- Baseline de trabajo: `41251863e80d59dc2b343784203df54e5d188dcb`.
- Minecraft 1.21.1, NeoForge 21.1.265 y Java Microsoft OpenJDK 21.0.11.
- Artefacto CMI probado: `create-military-integration-0.1.0-dev.jar`, **699.381 bytes**, SHA-256 **`C45193F5022D527EBB2B82ECCDBBAA73D8233A1E8D3F1F914EA23E4296803F9E`**. Conserva el versionado `0.1.0-dev`.
- Instalador NeoForge 21.1.265 usado para el entorno temporal: **6.992.412 bytes**, SHA-256 `A547CCC30A80A675D1C61D04B55D10C45C39A86971E09731482C50A24399D1A2`.
- Los logs completos y las clases exportadas por Mixin están preservados en `%TEMP%\cmi-cycle10a2-41251863\profiles\A-D\server`. No se agregan logs, mundos ni JAR de terceros al repositorio.

No se modificó el código de producción CMI. Los perfiles usan copias aisladas en TEMP, cuatro mundos independientes y puertos 25586–25589 enlazados a `127.0.0.1`; `online-mode=true` en todos. No se cambiaron reglas de firewall ni protecciones del equipo. Se instalaron únicamente el servidor aislado y sus dependencias verificadas; el aislamiento de egreso a nivel de sistema operativo no se certifica.

Los cuatro perfiles contienen exactamente las 13 dependencias obligatorias verificadas por `dependency-hashes.properties`, siete transitivas necesarias y el mismo JAR CMI. Los opcionales se limitan a:

| Perfil | Opcionales |
|---|---|
| A | Ninguno |
| B | Project: Explosive 0.7.2-beta, SHA-256 `3CBF5A76D8B6123A489DF54F0165C31DF6C5F6993DD07E9506232FCB3F3CEBB2` |
| C | Create: The Air War 5.00, SHA-256 `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C`; Aeronautics 1.3.2 bundle, SHA-256 `A3F330D4757640F8715D991A43EEDB826E4D0E51558D859C843AE6693BD35F1E` |
| D | Project: Explosive y los mismos Air War/Aeronautics de C |

El hash del JAR CMI y las 13 dependencias obligatorias se comprobaron en las cuatro carpetas de mods. No se incluyó Warnautics CE. Las siete transitivas son las mismas versiones y hashes documentados en [Ciclo 10.A](CYCLE-10A-RUNTIME-BOOTSTRAP.md).

| Dependencia obligatoria | SHA-256 |
|---|---|
| `create-1.21.1-6.0.10.jar` | `EF87FE5709F1BA1F5B8BB20A2925B5AFB4669E178FD6D8BF10C167759EEFE37A` |
| `sable-neoforge-1.21.1-2.0.6.jar` | `9C199157843BF953A47DFF625FC5BB41C01A90538D35AD18E6996BBCB8A617C2` |
| `createbigcannons-5.11.7+mc.1.21.1.jar` | `EA017AB94637032D039899D88404838D173FA0E6286657CAE6A6C3AF459E87CA` |
| `cbcmodernwarfare-0.0.6v+mc.1.21.1-neoforge.jar` | `F8BBFCB4766F08A88C773A60AA154C4EB9704F974266E00F00569C765667A348` |
| `cbcwariumce-1.2.0.jar` | `A1A6D1F972F61E2CD5BD1A78AA19A858964F9A26E97A238962552073921DE85B` |
| `wariumce-1.0.4.jar` | `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E` |
| `create_radar-5.1.3-1.21.1.jar` | `F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25` |
| `create-better-targeting-1.0.0.1.jar` | `D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55` |
| `Sable_Cleanup_0.4.0.jar` | `3FDA7E5BC60FD6123025AEBBAD342A82A57789373073F5C848D7649BA4A56964` |
| `ftb-teams-neoforge-2101.1.11.jar` | `E6BCD670493624E6906DF872A9C6AF4A33FE6405CAC57A32C59CD4CD5838C655` |
| `ftb-chunks-neoforge-2101.1.22.jar` | `4BA1B3352184FA7F6E2AA4BCA76EDD074867697D62344DFA50DCCCDB4DAB5217` |
| `minecolonies-1.1.1403-1.21.1.jar` | `C8D4373FFC8A76638C8EDF2BB6716F9209599032209C48D0D559B787F69A0561` |
| `more_missiles-1.1.0-NEOFORGE.jar` | `F4D8F60C09F7F51910F024B33A25A71BBBAA35B3EDBCCF5D4B81E45C7A987FE9` |

## Matriz runtime

| Perfil | Servidor, mundo, cierre y segundo arranque | Cliente | Conexión, sincronización y desconexión |
|---|---|---|---|
| A — sin PE ni Air War | **PASS**. Dos arranques completaron `Done`, cargaron el mundo de ese perfil, guardaron las dimensiones y cerraron normalmente. | **BLOCKED** | **BLOCKED** |
| B — con PE | **PASS**. Dos arranques completaron `Done`, cargaron/guardaron el mundo y cerraron normalmente. | **BLOCKED** | **BLOCKED** |
| C — con Air War y Aeronautics | **PASS**. Dos arranques completaron `Done`, cargaron/guardaron el mundo y cerraron normalmente. Los dos handlers Air War se aplicaron en ambos arranques. | **BLOCKED** | **BLOCKED** |
| D — con PE, Air War y Aeronautics | **PASS**. Dos arranques completaron `Done`, cargaron/guardaron el mundo y cerraron normalmente. Los dos handlers Air War se aplicaron en ambos arranques. | **BLOCKED** | **BLOCKED** |

No hubo crashes de servidor ni errores fatales de aplicación de mixins en las ocho ejecuciones. Se observaron advertencias de destinos de mixin opcionales ausentes (incluidas clases de CBC CAT/Simulated); no interrumpieron estos arranques y no se consideran prueba de compatibilidad de esos mods.

El intento de instalar NeoForge cliente en `bootstrap\client-base` terminó antes de iniciar Minecraft: el instalador indicó que no hay un perfil de Minecraft Launcher en ese directorio. Francisco confirmó que no hay una sesión autenticada disponible. No se reutilizó PrismLauncher ni se modificó un launcher activo, no se usaron credenciales y no se simuló autenticación. Por esa razón, ningún cliente llegó a la pantalla inicial y no se probó una conexión Minecraft real. El cierre normal del servidor no cuenta como desconexión de cliente.

## Aplicación runtime de Air War

Los logs de servidor C y D registran las entradas `Mixing airwar.AntiAircraftTargetAuthorizationMixin` hacia `hi.block.entity.AntiAircraftLauncherBlockEntity` y `Mixing airwar.AntiAircraftUpdateAuthorizationMixin` hacia `hi.network.AntiAircraftLauncherUpdatePacket`. Se observaron en ambos arranques de cada perfil. No se detectaron `MixinApplyError`, `InjectionError` ni `InvalidInjectionException`.

La exportación de Mixin de D contiene las clases transformadas:

- `.mixin.out/class/hi/block/entity/AntiAircraftLauncherBlockEntity.class`
- `.mixin.out/class/hi/network/AntiAircraftLauncherUpdatePacket.class`

La inspección de esas clases exportadas con `javap -c -p` confirma que sus métodos transformados invocan los handlers renombrados de CMI `cmi$keepSableTargetingClosed` y `cmi$authorizeUpdate`. Esto demuestra aplicación/weaving y la presencia de las llamadas inyectadas. **La invocación efectiva por una interacción de jugador permanece NOT TESTED**, porque el cliente no se pudo autenticar ni conectar.

## FTB Teams y comandos CMI

El JAR exacto de FTB Teams contiene pantallas cliente como `dev.ftb.mods.ftbteams.client.gui.MyTeamScreen`, `AllyScreen` e `InviteScreen`; el servidor cargó FTB Teams en A–D. La disponibilidad visual y operativa de la interfaz de equipo/alianzas es **NOT TESTED/BLOCKED** hasta iniciar un cliente autenticado. La presencia estática de esas clases no prueba una interfaz visible ni una integración jugable.

Se solicitó `help` en el servidor de cada perfil. Las respuestas runtime contenían 104, 111, 108 y 115 entradas de comandos respectivamente y **cero entradas `/cmi`**. C y D sí muestran comandos nativos de Air War, que no son comandos CMI. La comprobación de comandos dirigidos a jugadores desde un cliente conectado permanece **NOT TESTED**.

## Errores de recetas Warium CE

**FAIL (dependencia Warium CE; no bloqueó el arranque del servidor).**

Los mismos cuatro errores de parseo se repitieron en cada arranque de A–D (32 errores observados en ocho arranques). La receta usa una forma de ingrediente que el parser no acepta: intenta resolver claves `amount`/`id` o el formato `Compat`. La dependencia Warium CE 1.0.4 no se modificó.

| Receta | Valor de ingrediente que no se pudo parsear | Resultado |
|---|---|---|
| `wariumce:create_steel_pressing` | `{"item":"wariumce:steelplate"}` | No cargada |
| `wariumce:create_aluminum_press` | `{"item":"wariumce:aluminum_plate"}` | No cargada |
| `wariumce:create_gear_pressing` | `{"item":"wariumce:steel_gear"}` | No cargada |
| `wariumce:create_bent_component` | `{"item":"wariumce:bent_component"}` | No cargada |

Son errores de datos de recetas de Warium, no un fallo de arranque de CMI. Deben investigarse en esa dependencia por separado.

## Regresiones y verificadores

| Comprobación | Resultado |
|---|---|
| `verifyDependencies --offline` | **PASS**, 13 hashes obligatorios |
| `clean build --offline` | **PASS**, Java 21; JAR resultante coincide en tamaño y SHA-256 con el aprobado |
| `check --offline` | **PASS**, 35 suites existentes |
| `git diff --check` | **PASS** al revisar este informe |
| `Verify-MixinTargets.ps1` | **PASS**, 297 clases objetivo y nombres de métodos |
| `Verify-MixinContracts.ps1` | **PASS** estático: 385 selectores/miembros, 220 callsites INVOKE/FIELD/ordinal y 366 firmas de handlers |
| `Verify-SableBytecode.ps1` | **PASS** estático |
| `Verify-SableMountedSystems.ps1` | **PASS** estático; vínculos Sable siguen no ejecutables |
| `Verify-ProjectExplosiveCompatibility.ps1` | **PASS**, 55 comprobaciones |
| `Verify-ProjectExplosiveInterception.ps1` | **PASS**, 66 comprobaciones |
| `Verify-Artifact.ps1` | **PASS**, 334 clases Java 21, 96 mixins, sin JAR/clases de terceros empaquetados |

`Verify-MixinContracts.ps1` deja dos firmas coercionadas/mapeadas sin resolución estática: `AntiAircraftTargetAuthorizationMixin.cmi$keepSableTargetingClosed` y `AntiAircraftUpdateAuthorizationMixin.cmi$authorizeUpdate`. Los logs y las clases exportadas de C/D resuelven la incertidumbre de **aplicación runtime**, pero no de ejecución funcional del handler.

## Limitaciones, incidencia y dictamen

- No existe una sesión de cliente autenticada disponible; el usuario confirmó que debe quedar bloqueada. El cliente A–D, la conexión, sincronización, desconexión, segundo arranque del cliente y la pantalla FTB Teams no se probaron.
- No se probaron interacciones, sincronización de payloads ni la ejecución funcional de los handlers Air War. No se certifica comportamiento jugable.
- Los cuatro errores de recetas Warium persisten en todos los perfiles.
- No se alteró firewall ni se afirma aislamiento de egreso del proceso. Los servidores se enlazaron exclusivamente a loopback y terminaron sin dejar listeners en 25586–25589.
- **Incidencia de alcance local:** el comando `--help` del instalador escribió su log por defecto, `neoforge-21.1.265-installer.jar.log`, en el checkout ajeno de KxCraft. La revisión automática rechazó retirar ese archivo generado por esta ejecución; permanece sin modificar. No se tocaron código, configuraciones, instalaciones de PrismLauncher, servidor ni mundos de KxCraft. El log no se incorpora a este repositorio.

**NO-GO para cerrar 10.A.2.** Se acredita el bootstrap dedicado A–D, los segundos arranques, el guardado/cierre, la ausencia runtime de comandos CMI y la aplicación de los dos handlers Air War. La validación cliente-servidor y la UI de FTB Teams son criterios centrales aún bloqueados, por lo que no hay dictamen de aceptación favorable. No iniciar 10.B. Los logs y mundos descartables permanecen en el fixture local; solo este informe se publicará.

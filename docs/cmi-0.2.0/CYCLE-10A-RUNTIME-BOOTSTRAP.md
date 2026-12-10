# CMI 0.2.0 — Ciclo 10.A: Runtime Bootstrap

**Dictamen: NO-GO.** La validación estática queda aprobada, pero el arranque dedicado falla en los cuatro perfiles por una inyección obligatoria de CMI con cero sitios coincidentes. El cliente no quedó validado y no se alcanzaron las pruebas de mundo, conexión, detención normal ni segundo arranque. No se modificó código de producción; la causa se entrega a SOL para diagnóstico.

## Alcance y artefacto

- Rama y baseline: `develop/cmi-0.2.0`, `794714b90b39769cf6c6d6e7e07ea35e8764fbb2`.
- Artefacto probado: `create-military-integration-0.1.0-dev.jar`, **700.422 bytes**, SHA-256 `00A618C250A27BA354D3890B38711337FDAB9A0410C87683BDFD3E7E0B75A3B2`.
- El mod sigue declarando `0.1.0-dev`; no se cambió su versión.
- Entorno: Windows 11, Java Microsoft OpenJDK 21.0.11, Minecraft 1.21.1, NeoForge 21.1.265. Equipo: Ryzen 7 5700X, 8 núcleos/16 hilos, 32 GB RAM.
- Argumentos del servidor: `-Xms3G -Xmx6G`, `-Dmixin.debug.verbose=true`, `-Dmixin.debug.export=true`; cada perfil tuvo directorios separados para mods, config, logs y mundo.
- Puertos dedicados: A `25586`, B `25587`, C `25588`, D `25589`; `server-ip=127.0.0.1`, RCON desactivado y `online-mode=false` para el laboratorio local.

El JAR aprobado se verificó antes y después de `check`; conservó el tamaño y SHA-256 indicados. No se modificaron KxCraft, sus mundos, su servidor, PrismLauncher ni sus instancias. Los JAR de terceros y los logs de runtime permanecen únicamente en el fixture temporal; no se agregan al repositorio.

## Inventario y hashes

Las 13 dependencias obligatorias coinciden con `dependency-hashes.properties` y fueron comprobadas en las ocho carpetas aisladas de mods (cliente y servidor, perfiles A–D).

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

El conjunto de dependencias transitivas independientes se copió al laboratorio y se validó por SHA-256. No se añadieron al proyecto ni se empaquetaron en CMI.

| Dependencia transitiva | Bytes | SHA-256 |
|---|---:|---|
| `architectury-13.0.11-neoforge.jar` | 584.734 | `9CC92F2C09533FC5482C60F993BD891C655A0E32B637037CDCB7C2B23ADEDEEB` |
| `blockui-1.0.209-1.21.1.jar` | 468.001 | `EEC023231B21A606306CAC6C588B5B07F51741F5E5BC831DBA709D52332B82AB` |
| `domum-ornamentum-1.0.231-main.jar` | 1.143.596 | `04C0C902BDBCBD48E38BEE5A323907AE0B7B7DB4FF4A3E4DA7C45334B65610A1` |
| `ftb-library-neoforge-2101.1.38.jar` | 1.477.837 | `D6947E69ED3A7204DD563BF380014FDA7146CAA35922ED4455507A40E407A4DA` |
| `geckolib-neoforge-1.21.1-4.9.3.jar` | 634.531 | `20A1995E4074F387FF549E2C57EA79DD7D41EE83C6AFB9DD6A6E840E592D1C47` |
| `ritchiesprojectilelib-2.1.2+mc.1.21.1-neoforge.jar` | 76.369 | `CC509060833736FB650AA4C36B1CE33A7EEEB9CA6E9F8E80A7C951C9E7487B24` |
| `structurize-1.0.832-1.21.1.jar` | 1.063.849 | `B6EDE7635C63A80BD3D034C1AD3E74C648B8478F341F883D7D29C3DCF90B79CE` |

Artefactos opcionales, disponibles solo en sus perfiles:

| Artefacto | Bytes | SHA-256 |
|---|---:|---|
| `projectexplosive-0.7.2-beta.jar` | 2.312.908 | `3CBF5A76D8B6123A489DF54F0165C31DF6C5F6993DD07E9506232FCB3F3CEBB2` |
| `create_the_air_wars-5.00.jar` | 21.313.903 | `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C` |
| `create-aeronautics-bundled-1.21.1-1.3.2.jar` (transitiva de Air War) | 33.123.131 | `A3F330D4757640F8715D991A43EEDB826E4D0E51558D859C843AE6693BD35F1E` |

El contenedor Aeronautics anterior incluye `aeronautics` 1.3.2 como JAR anidado (SHA-256 `97FBF1E27F38674145B8521B140613DC8258BEA7EFCA456DC2686E22BD683933`). Air War declara la dependencia con mod ID `aeronautics`; por eso C y D se repitieron con el contenedor exacto del perfil objetivo. El instalador NeoForge 21.1.265 usado para el laboratorio mide 6.992.412 bytes y su SHA-256 es `A547CCC30A80A675D1C61D04B55D10C45C39A86971E09731482C50A24399D1A2`.

El cliente base fue Minecraft 1.21.1; su JAR coincide con el SHA-1 oficial `30c73b1c5da787909b2f73340419fdf13b9def88`. El índice de assets 17 descargó y verificó 3.913 objetos contra sus SHA-1 y tamaños publicados (829.127.223 bytes en total).

## Matriz de perfiles dedicados

| Perfil | Configuración | Resultado del servidor |
|---|---|---|
| A | 13 obligatorias, transitivas, sin Project: Explosive ni Air War | **FAIL**: tras completar las transitivas, falla el redirect `FireControllerPersistenceMixin` durante la carga de Create: Radars. |
| B | A + Project: Explosive, sin Air War | **FAIL**: mismo `InjectionError` en `FireControllerPersistenceMixin`. |
| C | A + Air War + Aeronautics 1.3.2, sin Project: Explosive | **FAIL**: mismo `InjectionError` una vez satisfecha la dependencia de Aeronautics. |
| D | A + Project: Explosive + Air War + Aeronautics 1.3.2 | **FAIL**: mismo `InjectionError`. |

La primera ejecución de A reveló siete transitivas ausentes; se añadieron desde el fixture y se verificaron antes de repetir A. La primera ejecución de C y D indicó que faltaba el mod ID `aeronautics`; esa preparación se corrigió con Aeronautics 1.3.2 y luego se repitieron ambos perfiles. Esos fallos de preparación inicial no se presentan como resultados finales. Los cuatro intentos finales alcanzaron la fase de construcción de mods y fallaron por la misma causa de CMI.

## Fallo causal de runtime

En los cuatro perfiles, NeoForge intenta aplicar `safety.FireControllerPersistenceMixin` de CMI a `com.happysg.radar.block.controller.firing.FireControllerBlockEntity`. El mixin tiene un `@Redirect` sobre `write(CompoundTag, HolderLookup.Provider, boolean)` que busca una invocación a `SmartBlockEntity.read(CompoundTag, HolderLookup.Provider, boolean)`. El bytecode exacto de Create: Radars 5.1.3 muestra que `FireControllerBlockEntity.write` llama a `SmartBlockEntity.write` en el desplazamiento 4; la invocación a `SmartBlockEntity.read` está en el método `read`.

El log de NeoForge registra: `InjectionError ... cmi$writeParent ... failed injection check, (0/1) succeeded. Scanned 0 target(s)`. Esto es un fallo bloqueante de integración de CMI, no una dependencia opcional ausente. `Verify-MixinTargets.ps1` no lo detectó porque certifica clases y nombres de métodos objetivo, no el descriptor de la llamada interna ni su presencia en el método indicado. No se desactivó ni relajó ningún mixin.

El fallo aparece al inicializar Create: Radars, antes de que el servidor abra el puerto o cargue el mundo. Los directorios `world` no se crearon. No hubo conexión de cliente, sincronización, registro runtime de CMI, consulta de comandos, detención normal ni segundo arranque. Las advertencias por clases opcionales ausentes en los perfiles sin esos mods no se consideran causa del fallo fatal.

## Cliente

**NOT TESTED en A, B, C y D.** Se prepararon carpetas aisladas para los cuatro clientes con sus JAR y configuraciones separados. El intento de A mediante `BootstrapLauncher` no llegó a la ventana ni al menú: el runner local registró el objetivo `forgeclient`, pero la tabla de mods marcó `minecraft` como `[MISSING]` y `CommonLaunchHandler.runTarget` terminó con `NoSuchElementException`. Esta ejecución no se atribuye a CMI ni cuenta como arranque de cliente. B, C y D no se lanzaron mientras el runner cliente no estuviera validado. No se usó una sesión autenticada, no se ingresaron credenciales ni se simuló interacción humana.

Por tanto, los perfiles cliente no se declaran PASS ni equivalentes a los servidores. La aceptación de cliente, conexión y comportamiento jugable queda pendiente.

## Verificaciones

- `verifyDependencies --offline`: **PASS**; las 13 dependencias obligatorias coinciden con sus hashes.
- `check --offline`: **PASS**; las 35 suites existentes regresaron PASS.
- `Verify-MixinTargets.ps1`: **PASS**, 298 clases objetivo y nombres de métodos declarados. No certifica el callsite interno que falló en runtime.
- `Verify-SableBytecode.ps1`: **PASS**, comprobación estática.
- `Verify-SableMountedSystems.ps1`: **PASS**, comprobación estática.
- `Verify-ProjectExplosiveCompatibility.ps1`: **PASS**, 55 comprobaciones y 0 fallos.
- `Verify-ProjectExplosiveInterception.ps1`: **PASS**, 66 comprobaciones y 0 fallos; estático.
- Hash del JAR aprobado después de las verificaciones: sin cambios.
- `git diff --check`: **PASS**, ejecutado sobre el informe staged.

Los verificadores estáticos y las regresiones no sustituyen el arranque, el tejido de mixins ni las pruebas funcionales en Minecraft.

## Línea base y límites del laboratorio

Los tiempos desde el primer registro de ModLauncher hasta el fallo fatal fueron A **13,81 s**, B **11,60 s**, C **11,97 s** y D **12,26 s**. Son tiempos de inicio hasta error, no tiempos de arranque satisfactorio. Se asignaron `-Xms3G/-Xmx6G` al servidor; no se obtuvo una medición válida de heap usado, tiempo de conexión, TPS o MSPT. No hubo mundo/ticks en reposo para medir TPS/MSPT. No se afirma una mejora ni una línea base de rendimiento jugable.

Los puertos se configuraron en loopback y no quedó ningún proceso Java ni listener en esos puertos después de los intentos. El laboratorio usó directorios, configs, mundos y logs propios; no reutilizó mundos de KxCraft. La descarga de instalador, bibliotecas y assets se limitó a fuentes oficiales verificadas. No se aplicó una regla de firewall para restringir egreso del proceso; el aislamiento de red a nivel de sistema operativo no queda acreditado.

Los logs completos y crash reports quedan preservados localmente dentro del directorio temporal del laboratorio, incluidos los primeros intentos corregidos de C y D. No se versionan logs, crash reports, mundos, credenciales ni JAR de terceros.

## Dictamen y siguiente paso

**NO-GO para cerrar 10.A.** Se acreditó una incompatibilidad fatal de runtime en el artefacto CMI aprobado y los cuatro perfiles de servidor. Los clientes no fueron validados y las pruebas de mundo, conexión, comandos runtime, cierre y reinicio no pudieron ejecutarse. Los resultados estáticos permanecen PASS, pero no compensan el fallo de carga.

El diagnóstico concreto para SOL es revisar el contrato de `FireControllerPersistenceMixin`: el redirect está declarado en `write` para una llamada `SmartBlockEntity.read`, mientras que el bytecode fijado llama allí a `SmartBlockEntity.write`. No se modificó ese código ni ningún otro archivo de producción. La reanudación de runtime dependerá del dictamen de SOL sobre la corrección y de repetir los perfiles obligatorios con el artefacto aprobado resultante.

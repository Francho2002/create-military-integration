# CMI 0.2.0 — Ciclo 10.A.3: Assisted Client–Server Validation

**Estado:** EN CURSO — **NO-GO** para cerrar 10.A.3. No iniciar 10.B.

**Baseline:** `51d3d836a3857a2b9b3934e3f4d608464c775248`
**JAR CMI:** 699.381 bytes; SHA-256 `C45193F5022D527EBB2B82ECCDBBAA73D8233A1E8D3F1F914EA23E4296803F9E`.

## Alcance y aislamiento

Se preparó un fixture temporal independiente en `%TEMP%\cmi-cycle10a3-assisted-51d3d836a3857a2b`. Los mundos, mods, configs y logs A–D son copias de prueba; los servidores se configuraron con `server-ip=127.0.0.1`, puertos `25686`–`25689` y `online-mode=true`. La copia portable de Prism fue autenticada manualmente por el Director. No se leyeron, copiaron ni registraron credenciales.

No se modificó código CMI, las 13 dependencias obligatorias, dependencias opcionales, KxCraft, el Prism instalado, mundos de producción, configuración activa ni servidor de producción. No se incorporó Warnautics CE. No se repitieron las 35 suites ni la matriz de arranque ya aprobadas en 10.A.2; los servidores se iniciaron únicamente para las sesiones cliente de esta validación.

Los listeners A y C permanecen activos en loopback sin clientes. El runner invocado por `Start-CmiProfile.cmd` tiene stdin cerrado en esta ejecución, por lo que no acepta el comando de consola `stop`. No se forzaron procesos. B y D se detuvieron normalmente y registraron el guardado de dimensiones.

El aislamiento de archivos y los listeners loopback se verificaron. **El aislamiento de salida de red no está acreditado**: durante el inicio de C, Prism solicitó metadatos públicos de recursos a `piston-meta.mojang.com`. No se alteraron reglas de firewall ni se intentó bloquear tráfico. Este contacto no prueba envío de credenciales; no se inspeccionó ni extrajo información de cuenta.

## Matriz de conexión, sincronización y persistencia

| Perfil | Cliente/servidor | Conexión y reconexión | Sincronización observada | Persistencia tras reinicio | Estado |
|---|---|---|---|---|---|
| **A — sin Project: Explosive ni Air War** | Cliente y servidor aislados | Conexión, desconexión y reconexión; además se conectó al segundo arranque del servidor | Mundo y terreno visibles; el jugador reapareció en la ubicación de prueba registrada | El mundo/cuenta de jugador cargó después del reinicio. El equipo se creó después de ese reinicio, así que su persistencia no se probó en A | PASS para conexión, reconexión y sincronización básica; PASS limitado de mundo/jugador tras reinicio |
| **B — Project: Explosive** | Cliente y servidor aislados | Conexión directa, desconexión/reconexión y reconexión después de reiniciar servidor | Mundo cargado y GUI nativa de FTB Teams visible | El equipo nativo creado antes del reinicio volvió a cargarse; el log informa `1 known players, 2 teams total` y la GUI mostró el equipo y su panel de Diplomacia | PASS para conexión, reconexión, sincronización y persistencia de equipo |
| **C — Air War + Aeronautics** | Cliente y servidor aislados | Conexión inicial; luego se inició de nuevo el servidor para una sesión cliente y la reconexión también llegó al mundo | Terreno visible tras el ingreso | No se verificó posición/estado funcional específico tras el reinicio | PASS para conexión, reconexión y sincronización básica; persistencia funcional NOT TESTED |
| **D — Project: Explosive + Air War + Aeronautics** | Cliente y servidor aislados | Conexión directa y dos reconexiones aceptadas por el servidor | El mundo cargó en la primera conexión y tras las reconexiones | D no se reinició como prueba de persistencia; el servidor sí guardó las dimensiones al detenerse | PASS para conexión, reconexión y sincronización básica; persistencia tras reinicio NOT TESTED |

En B, el descubrimiento LAN anunciado una vez no conectó; la dirección directa `127.0.0.1:25687` sí. Esto es una limitación del anuncio local del fixture, no un fallo de la conexión directa.

Los logs copiados registran las sesiones. El cliente mostró el mundo en pantalla. El colector no encontró capturas PNG; las imágenes observadas durante la interacción no se guardaron como artefactos independientes.

## FTB Teams y comandos

La GUI original de FTB Teams se abrió en A y B. En A, la pantalla de Diplomacia informó que el jugador todavía no tenía una facción/equipo y pidió volver a abrirla después del cambio. En B se creó un equipo con la interfaz original; tras apagar y reiniciar el servidor, FTB Teams registró dos equipos y la GUI volvió a mostrar el equipo con el botón/panel Diplomacia. No se cambiaron relaciones diplomáticas ni la política territorial.

En A se escribió `/cmi` en el campo de chat, pero **no se envió**. El cliente mostró `Unknown or incomplete command`. Es evidencia parcial de que la raíz no estaba en el árbol cliente de ese perfil; no acredita por sí sola la ausencia del registro en todos los perfiles. No se ejecutó ningún comando CMI.

La interfaz fue observada en A/B; no se verificó independientemente en C/D. La sincronización de un equipo tras reinicio se verificó en B.

## Handlers pendientes de Air War

| Handler | Resultado 10.A.3 | Evidencia y límite |
|---|---|---|
| `AntiAircraftUpdateAuthorizationMixin.cmi$authorizeUpdate` | **NOT TESTED** | En C se localizó y sostuvo el ítem nativo Anti-Aircraft Launcher en el mundo de prueba. No quedó acreditada la colocación del bloque ni se abrió su menú; no se guardó ni releyó un filtro. Por tanto, el handler no se considera ejecutado funcionalmente. No hubo munición ni objetivo. |
| `AntiAircraftTargetAuthorizationMixin.cmi$keepSableTargetingClosed` | **NOT TESTED** | No se generó un evento de selección o actuación contra Sable. No se preparó un escenario armado para forzar el handler. |

El colector informó cero líneas de log con el patrón de mixins Air War. Esto **no prueba** que los mixins no se aplicaran: sus handlers no tienen confirmación por log y no se obtuvo evidencia de una invocación funcional. Los logs de servidor C/D incluyen además el aviso `Reference map 'create_the_air_wars.refmap.json' ... could not be read`; los servidores llegaron a `Done`, pero este aviso no acredita aplicación ni fallo de esos handlers. La inspección/verificación de 10.A.2 no sustituye la prueba funcional.

## Incidencia independiente: recetas Warium CE

Los perfiles A–D reprodujeron en sus logs de servidor los mismos cuatro errores de parseo de recetas Warium CE; en C y D se recopilaron en sus arranques actuales. Las recetas son:

- `wariumce:create_steel_pressing`
- `wariumce:create_aluminum_press`
- `wariumce:create_gear_pressing`
- `wariumce:create_bent_component`

El parser no acepta los objetos de ingrediente con forma `{"item":"…"}` y solicita el esquema `amount/id` o `Compat`. Se conserva como incidencia ajena al alcance. No se modificó Warium CE.

## Evidencias y reproducibilidad

El colector `Collect-Evidence.ps1` guardó manifiestos, logs cliente/servidor, estado del listener, hash de CMI y hashes de dependencias opcionales en el fixture temporal. Últimas capturas:

- A: `evidence/A/20261223-194159`
- B: `evidence/B/20261223-194838`
- C: `evidence/C/20261223-200701`
- D: `evidence/D/20261223-200443`

En todos los manifiestos, el JAR CMI mide 699.381 bytes y coincide con el SHA-256 aprobado. Las dependencias opcionales de B, C y D coinciden con sus hashes aprobados. No se copiaron archivos de cuentas, tokens, mundos ni logs de Prism. Las evidencias permanecen en el laboratorio temporal y no se agregaron al repositorio.

| Artefacto opcional observado | SHA-256 |
|---|---|
| Project: Explosive 0.7.2-beta | `3CBF5A76D8B6123A489DF54F0165C31DF6C5F6993DD07E9506232FCB3F3CEBB2` |
| Create: The Air War 5.00 | `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C` |
| Aeronautics 1.3.2 | `A3F330D4757640F8715D991A43EEDB826E4D0E51558D859C843AE6693BD35F1E` |

Limitaciones: no hay capturas persistidas de pantalla; el egress de red no quedó restringido/verificado; no se acreditó el guardado del menú nativo de Air War; y no se ejecutó la ruta de targeting Sable. La persistencia de equipo se probó en B, no en los cuatro perfiles.

## Verificaciones y dictamen

- **Sin cambios de código:** no se ejecutaron `clean build`, `check`, las 35 regresiones ni los verificadores estáticos de nuevo, conforme al alcance de 10.A.3.
- **Runtime:** los cuatro perfiles cargaron mundos de prueba y aceptaron conexión cliente-servidor. A–D aceptaron reconexiones; A/B también aportan evidencia de mundo/cuenta después de reinicio, y B de persistencia de FTB Teams.
- **No acreditado:** ejecución funcional de ambos handlers Air War; validación de GUI FTB en C/D; persistencia por reinicio en C/D; aislamiento de egreso.
- **Recursos:** no se midieron heap, TPS, MSPT ni tiempo controlado de conexión. No se infieren resultados de rendimiento.
- **Estado del laboratorio:** A y C siguen escuchando únicamente en `127.0.0.1` porque los runners no admiten stdin. B/D se detuvieron normalmente. No se terminó ningún proceso a la fuerza.

**Dictamen: NO-GO.** La conectividad base de A–D y la persistencia de un equipo de FTB Teams en B están acreditadas. No se cierra 10.A.3 porque los dos handlers Air War solicitados siguen sin ejecución funcional demostrada y el aislamiento de salida de red no fue verificado. No iniciar 10.B.

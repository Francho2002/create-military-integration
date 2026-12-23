# CMI 0.2.0 — Ciclo 10.A.3: Assisted Client–Server Validation

**Estado:** **GO CONDICIONADO** autorizado por el Director para cerrar 10.A.3 e iniciar 10.B. Las pruebas manuales pendientes siguen como deuda; no se convierten en resultados PASS ni en compatibilidad funcional acreditada.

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
| **D — Project: Explosive + Air War + Aeronautics** | Cliente y servidor aislados | Conexión directa y dos reconexiones antes del reinicio; el servidor se reinició después y alcanzó `Done` | Mundo y terreno visibles antes del reinicio; post-reinicio, sin cliente disponible para comprobar sincronización | El archivo persistente de FTB Teams mantiene `CMI 10A3 D`; la GUI post-reinicio queda NOT TESTED | PASS para conexión/reconexión antes del reinicio y persistencia en disco; sincronización de GUI tras reinicio NOT TESTED |

En B, el descubrimiento LAN anunciado una vez no conectó; la dirección directa `127.0.0.1:25687` sí. Esto es una limitación del anuncio local del fixture, no un fallo de la conexión directa.

Los logs copiados registran las sesiones. El cliente mostró el mundo en pantalla. El colector no encontró capturas PNG; las imágenes observadas durante la interacción no se guardaron como artefactos independientes.

## FTB Teams y comandos

La GUI original de FTB Teams se abrió en A, B, C y D. En A, la pantalla de Diplomacia informó que el jugador todavía no tenía una facción/equipo y pidió volver a abrirla después del cambio. En B se creó un equipo con la interfaz original; tras apagar y reiniciar el servidor, FTB Teams registró dos equipos y la GUI volvió a mostrar el equipo con el botón/panel Diplomacia. En C y D, el equipo y el aviso de política de CMI se observaron en vivo antes de los reinicios adicionales descritos abajo. No se cambiaron relaciones diplomáticas ni la política territorial.

En A se escribió `/cmi` en el campo de chat, pero **no se envió**. El cliente mostró `Unknown or incomplete command`. Es evidencia parcial de que la raíz no estaba en el árbol cliente de ese perfil; no acredita por sí sola la ausencia del registro en todos los perfiles. No se ejecutó ningún comando CMI.

La interfaz fue observada en A–D antes de los reinicios adicionales descritos en el seguimiento. La sincronización de un equipo tras reinicio se verificó en B; en D, el archivo de estado persistente está presente pero falta la comprobación de la GUI post-reinicio.

## Handlers pendientes de Air War

| Handler | Resultado 10.A.3 | Evidencia y límite |
|---|---|---|
| `AntiAircraftUpdateAuthorizationMixin.cmi$authorizeUpdate` | **NOT TESTED** | En C/D se identificó el ítem nativo Anti-Aircraft Launcher, pero no quedó acreditada la colocación del bloque ni se abrió su menú; no se guardó ni releyó un filtro. Por tanto, el handler no se considera ejecutado funcionalmente. No hubo munición ni objetivo. |
| `AntiAircraftTargetAuthorizationMixin` (`cmi$filterAuthorizedTargets`, `cmi$authorizeNativeLaunch`, `cmi$keepSableTargetingClosed`) | **NOT TESTED** | No se observó selección, denegación ni lanzamiento de un objetivo en Minecraft. No se preparó un escenario armado con una plataforma Sable. La verificación de logs o el bytecode no sustituyen el resultado funcional. |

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

**Estado técnico antes de la autorización de cierre:** NO-GO por handlers Air War sin prueba funcional, guiado post-reinicio no observado en C/D y egress no acreditado. La autorización del Director consignada abajo permite cerrar 10.A.3 con condiciones; no modifica esos resultados.

## Seguimiento de ejecución en C/D

La sesión de C observó la GUI de FTB Teams abierta, el equipo de prueba `FranchoBro's Team` sincronizado y el aviso de política territorial de CMI. No se alteraron relaciones diplomáticas. C no se reinició; permanece escuchando únicamente en `127.0.0.1:25688`.

En D, la GUI original de FTB Teams mostró el equipo `CMI 10A3 D` y el aviso de política territorial de CMI antes del reinicio. D se detuvo normalmente a las 20:35:10, volvió a arrancar a las 20:36:34 y alcanzó `Done` a las 20:37:01. El cliente no pudo volver a abrirse: Prism portable apareció minimizado y la captura falló con `window is minimized`; un reintento tras actualizar la selección de ventana falló igualmente. Por eso la GUI y su sincronización después del reinicio quedan **NOT TESTED**. El archivo persistente de FTB Teams contiene `CMI 10A3 D` y conserva `create_military_integration:territorial_policy = WARNING`; su archivo de party se guardó a las 20:38:49. Esto acredita persistencia del estado en disco, pero no reemplaza la verificación cliente-servidor post-reinicio.

El servidor D se detuvo normalmente a las 20:38:49; el log registra guardado completo de las dimensiones y su listener ya no está activo. Se intentó enviar `stop` a los runners previos de A y C, pero ambas sesiones responden `stdin is closed`; `enable-rcon=false` en esos perfiles. A y C continúan en escucha solo loopback (`25686` y `25688`). No se terminaron procesos forzosamente. El laboratorio queda parcialmente activo hasta que esos runners puedan recibir una parada normal.

| Comprobación adicional | Resultado | Alcance observado |
|---|---|---|
| FTB Teams en C | **PASS** para apertura, equipo y panel de Diplomacia/aviso CMI en la sesión en vivo; **NOT TESTED** tras reinicio | Sin cambios de relaciones; C no se reinició |
| FTB Teams en D | **PASS** antes del reinicio; **PASS** de persistencia del archivo de equipo en disco; **NOT TESTED** de GUI/sincronización tras reinicio | El cliente no se pudo restaurar desde Prism minimizado |
| `AntiAircraftUpdateAuthorizationMixin.cmi$authorizeUpdate` | **NOT TESTED** funcionalmente | Se identificó el ítem nativo, pero no se confirmó colocación, apertura de menú, actualización aceptada y relectura del valor desde el servidor |
| `AntiAircraftTargetAuthorizationMixin.cmi$keepSableTargetingClosed` y filtro de objetivo | **NOT TESTED** funcionalmente | No se observó una selección/denegación de objetivo en Minecraft; los logs de mezcla no se usan como evidencia funcional |
| Cambio autorizado por propietario | **NOT TESTED** como escritura persistente Air War | Solo se verificó la GUI de diplomacia y la creación de equipos FTB Teams; esto no prueba la autorización del packet antiaéreo |
| Rechazo de cambio por no propietario | **NOT TESTED** | No hubo una segunda cuenta autenticada; no se simularon identidades ni permisos |
| Aislamiento de salida de red | **NOT TESTED / NO ACREDITADO** | Loopback y separación de archivos/procesos de KxCraft están acreditados por separado. No se configuró ni verificó un bloqueo de egreso. |

El aislamiento respecto de KxCraft se acredita por rutas de archivos independientes, puertos propios y listeners vinculados solo a `127.0.0.1`; no equivale a aislamiento de egreso de red. Sin captura de paquetes ni regla de firewall, el egress del host/laboratorio no está probado.

| Tráfico legítimo | Evidencia/uso | Estado en esta validación |
|---|---|---|
| Cliente–servidor local | `127.0.0.1:25686`–`25689` | Observado; solo loopback |
| Autenticación de sesión Minecraft | Los logs identifican `sessionserver.mojang.com` y `api.minecraftservices.com` como servicios configurados. Una sesión autenticada fue preparada manualmente por el Director | Destinos identificados; no hay captura que demuestre cada conexión o el flujo de credenciales |
| Metadatos/recursos del cliente | Se observó solicitud de metadatos a `piston-meta.mojang.com`; assets ausentes pueden requerir descarga desde hosts de recursos como `resources.download.minecraft.net` | Metadatos observados; descarga de assets no medida en esta sesión |
| Consulta de versión de Create | El inicio de servidor registra comprobación contra `api.modrinth.com` | Intento registrado; respuesta/red no capturada |

No se modificó el firewall ni se declaró aislamiento de egreso. La lista anterior no es un inventario completo de destinos de red.

Las nuevas evidencias de servidor/cliente fueron recolectadas en el laboratorio temporal, sin capturas PNG: C `evidence/C/20261223-203927` y D `evidence/D/20261223-203923`. El manifiesto de D confirma `ListenerPresent=False` tras la parada normal; el de C confirma `ListenerPresent=True` y los cuatro errores de recetas Warium CE.

## Autorización de cierre y transición

El Director autoriza el **GO condicionado de 10.A.3** e inicia 10.B. Esta decisión es una autorización de secuenciación, no un resultado técnico adicional. Permanecen como deuda para la validación exhaustiva del candidato final: GUI/sincronización FTB Teams en C/D tras reinicio, ejecución funcional de ambos handlers Air War, prueba de rechazo con un segundo propietario autenticado, parada normal de los servidores A/C e aislamiento de egreso. Ninguno de esos elementos se declara PASS ni se usa para habilitar funciones bloqueadas.

Warnautics CE permanece fuera. Las cuatro incidencias de recetas Warium CE no se corrigen en esta etapa. Las limitaciones de actuación montada Sable definidas en 09.C no se habilitan por este cierre condicionado.

# CMI 0.2.0 — Ciclo 09.C: seguridad territorial y cierre

**Rama:** develop/cmi-0.2.0
**Baseline:** d4587610a464df0b7e3b282cbbbae3f4a84f39b0
**Alcance:** cierre estático del Ciclo 09. No incluye ejecución de Minecraft ni QA jugable.

## Resultado

Se retiró el único comando de CMI que seguía registrado, /cmi heat. No se agregó una fuente térmica nueva. Las aeronaves Sable se representan como contactos de temperatura desconocida, por lo que no pasan el filtro térmico de los buscadores IR. La información histórica hot continúa en el formato de mundo anterior y no vuelve a otorgar elegibilidad.

La revisión focalizada no encontró una consulta de FTB Chunks o MineColonies que use coordenadas internas de un plot como posiciones físicas. Los trayectos territoriales comprobados continúan fallando cerrados ante coordenadas, referencias, chunks o transformaciones indeterminadas. No se cambió la política diplomática, los límites de consulta ni la actuación montada.

**Dictamen:** GO para cerrar el desarrollo estático del Ciclo 09: todas las verificaciones enumeradas abajo pasaron. El comportamiento runtime y la publicación siguen siendo NO-GO hasta que QA complete los bloqueantes del Ciclo 10. Los sistemas de actuación montada Sable continúan expresamente bloqueados.

## Firma térmica y comandos

Los artefactos fijados no proporcionan una fuente térmica nativa cuya relación vigente con un subnivel Sable esté acreditada. IFF, propiedad, proximidad, globos y etiquetas genéricas no prueban temperatura. No se añadió una simulación.

CombatServices.ship ahora construye los contactos Sable con MilitaryContact.sableSublevel, cuyo ThermalEvidence es UNKNOWN y cuyo indicador positivo hot es falso. Los consumidores IR existentes solo consideran candidatos con hot == true; el estado desconocido, por tanto, no crea elegibilidad. La heurística preexistente para ciertas entidades vivas ordinarias se conserva y se etiqueta como heurística de resistencia al fuego, no como medición térmica ni evidencia de calor de una plataforma.

La lista hot de CmiData se sigue leyendo y serializando con la misma clave para preservar mundos históricos. Sus accesores quedan marcados como obsoletos y no tienen consumidores de producción. No se migran ni eliminan esos registros. El nuevo test verifica una lectura y reserialización del NBT antiguo, y comprueba por separado que un contacto Sable permanece desconocido.

Se eliminó del registro de eventos de CreateMilitaryIntegration el handler Brigadier, junto con registerCommands, la persistencia de configuración exclusiva del comando, sus imports y la traducción cmi.command.heat.updated. También se eliminó el helper de pruebas que construía ese árbol. Las regresiones y Verify-SableMountedSystems.ps1 ahora comprueban que las fuentes de producción no registren comandos CMI mediante RegisterCommandsEvent, Commands.literal, CommandDispatcher o dispatcher.register.

## Coordenadas, territorio y propiedad

| Dato o consulta | Espacio usado | Resultado de la revisión |
|---|---|---|
| MountedBlockReference.position | Coordenadas locales del componente en el plot | Se traduce mediante LevelPlot.toGlobal y el mapeo local/almacenado antes de resolver el BlockEntity cargado. Una posición por sí sola no autoriza. |
| Resolved.storedPosition | Coordenadas almacenadas del plot en el nivel padre | Se usa para localizar el chunk/BlockEntity del plot; no se entrega como posición física de claim a FTB. |
| Resolved.worldCenter | Posición física transformada | Se calcula aplicando la pose actual del subnivel a la posición almacenada. Pose ausente, resultado no finito, identidad/dimensión incoherente o chunk no disponible impiden resolver. |
| SableFirstHit | Geometría local para consultar sólidos; punto de impacto transformado a mundo para territorio | territoryClear valida el punto físico, el límite del mundo y el chunk cargado antes de las comprobaciones independientes y FTB. plotPos solo conserva la coordenada geométrica del impacto dentro del plot. |
| TrajectorySafety | Muestras físicas para FTB/MineColonies; coordenadas inversas locales para colisión con geometría Sable | El corredor territorial opera sobre muestras del mundo. La pose inversa se usa para inspeccionar geometría del plot; errores de pose, geometría, holder o presupuesto bloquean el trayecto. |
| NativeExplosionProtection | BlockPos físico afectado por la explosión | Rechaza coordenadas inválidas, fuera del mundo o descargadas; considera protegido el espacio Sable en esta etapa, mantiene la consulta FTB y la protección independiente de MineColonies. |
| WariumWorldMutationProtection | ServerLevel y BlockPos físicos de la operación efectiva | Acepta únicamente el nivel servidor esperado, posición validada y chunk cargado. No transforma coordenadas internas en claims y bloquea posiciones de subnivel no integradas. |

Sable Cleanup continúa siendo la autoridad única de propiedad de subniveles. Los estados provisionales no se convierten en confirmados y CmiData no funciona como registro alternativo de propietarios. La propiedad del subnivel tampoco es permiso general para modificar su plot.

Los límites, la dimensión, la identidad actual del componente, la pose y la carga se revalidan en los servicios existentes. Las consultas no cargan chunks. Los presupuestos y ámbitos de consulta conservan su alcance por operación.

### Colocaciones, identidad y NBT

La ruta existente captura identidad persistente solo después del evento de colocación y la validación diferida de instancia, bloque, dimensión y cancelación. La invalidación de identidad copiada ocurre sobre el componente candidato observado; una colocación ya cancelada al entrar al handler se descarta, y una cancelación posterior impide acuñar una identidad nueva.

La invalidación es deliberadamente restrictiva: una restauración nativa del componente anterior que no conserve evidencia propia puede dejar ese componente sin identidad administrativa acreditada. CMI no restaura identidad desde coordenadas, datos copiados ni la instancia reemplazada. Esto puede requerir una nueva colocación autenticada y debe verificarse en QA.

Una copia externa de NBT puede duplicar una identidad antes de que CMI observe la colocación. La identidad versionada, familia, dimensión e instancia vigente permiten rechazar varios reemplazos observados, pero no prueban por sí solos la historia física de un NBT duplicado fuera de esos eventos. No se introdujo un registro global para intentar resolverlo; los casos dudosos quedan bloqueados.

## Actuación montada

Se conservan literalmente las barreras de producción:

- CiwsCoordinator.bindSableRadar: enlace administrativo de inspección; no ejecutable sobre Sable (cmiCiwsSableBindingExecutable=false).
- RadarSpearAutomation.bindSableRadar: enlace administrativo de inspección; no ejecutable sobre Sable (cmiRadarSableBindingExecutable=false).
- MountedBlockReference puede resolver una ubicación cargada para inspección, pero una referencia o UUID no constituye autoridad.
- No se añadió permiso por cambio aislado de flags, propiedad, lista de contactos o vínculo.

Esta es una limitación de funcionalidad, no una integración militar jugable. Si la distribución anuncia CIWS o Radar Spear operativos sobre plataformas Sable, el cierre runtime de esa funcionalidad es bloqueante y requiere otro dictamen; este ciclo no los habilita.

## Regresiones y verificaciones

Se conservan las 35 suites existentes. Se ampliaron NativeConfigurationRegression, ShipOwnershipRegression, GuidedMunitionsIntegrationRegression y FtbDiplomacyIntegrationRegression para comprobar:

- Cero registros Brigadier de CMI en las fuentes de producción.
- Ausencia de la escritura térmica por comando.
- Conservación del NBT histórico hot al cargar y guardar.
- Contacto Sable con evidencia térmica UNKNOWN, incluso cuando existe una entrada histórica para su UUID.
- Ruta de producción sin lectura del flag histórico.
- Conservación del estado de filtros IR y de la propiedad/diplomacia existentes.

Verify-SableMountedSystems.ps1 reemplazó las expectativas obsoletas del comando temporal por una búsqueda negativa de todos los puntos de registro Brigadier en producción. No se redujeron sus verificaciones de hashes, contratos Sable, resolución de plots, transformación física, ticking, identidad de endpoints o ausencia de actuación Sable.

Los tests deterministas ejercen las funciones de política, serialización y clasificación indicadas; no ejecutan un mundo, no prueban la restauración de un BlockEntity cancelado y no demuestran aplicación de mixins ni compatibilidad jugable.

## Matriz de QA para el Ciclo 10

| Escenario | Clasificación | Criterio verificable |
|---|---|---|
| Arranque dedicado y cliente con las 13 dependencias exactas | Bloqueante de publicación | Arranque sin errores, sin referencias cliente en servidor y con descriptors/mixins aplicados. |
| Project: Explosive y Air War presentes y ausentes | Bloqueante de publicación para compatibilidad opcional | Arranque y funcionamiento de CMI en ambos escenarios; ningún destino opcional debe convertirse en una dependencia dura. |
| FTB Teams, dueño actual, aliado, neutral, enemigo y guerra unilateral | Bloqueante de publicación | La autoridad efectiva corresponde a la política aprobada y cambios de propietario/diplomacia revocan decisiones anteriores. |
| Claims físicos FTB, MineColonies y territorio indeterminado | Bloqueante de publicación | Sin daño o tránsito autorizado por coordenadas internas; protecciones independientes y bloqueos conservadores se aplican en mundo real. |
| Ensamblaje/desensamblaje, descarga, reinicio, reemplazo y cambio de propietario Sable | Bloqueante para toda función montada anunciada | Referencia e identidad solo sobreviven cuando el componente conserva continuidad acreditable; sin esa evidencia, queda bloqueado. |
| Colocación cancelada y restauración nativa del BlockEntity original | Bloqueante para aceptación de identidad montada | Comprobar qué instancia restaura NeoForge y que una identidad anterior no se recupere por posición o copia. Pérdida de identidad es un bloqueo seguro, pero limita configuración. |
| Copia de NBT/ítem con identidad externa duplicada | Funcionalidad no acreditada; bloqueo conservador | Un duplicado no puede autorizar un segundo componente. Documentar el caso si el mecanismo nativo lo permite. |
| Persistencia histórica hot y nuevos contactos Sable | Comprobación de aceptación | La clave histórica sobrevive reinicios, pero no vuelve al contacto caliente; IR no adquiere subniveles Sable sin evidencia térmica aprobada. |
| Controles nativos, radar, Better Missiles y Air War | Bloqueante de publicación para las funciones anunciadas | Probar dueño/permisos, dimensión, reemplazo, cancelación, NBT y sincronización efectiva. |
| CIWS/Radar Spear sobre Sable | Funcionalidad no acreditada y bloqueada | Verificar que continúan sin ejecución. No tratarlos como disponibles ni habilitarlos por configuración. |
| Cargas, límites de consulta, descarga y liberación de referencias | Bloqueante de estabilidad | Sin cargas forzadas, crecimiento no acotado ni tickets duplicados; resultados de rendimiento medidos en runtime. |
| Perfil objetivo KxCraft | Bloqueante para afirmar compatibilidad de distribución | Ejecutar QA en instancia aislada representativa con las versiones/hash aprobados, sin reemplazar perfiles activos como parte de este ciclo. |

Las limitaciones de temperatura de Sable y de actuación montada no se consideran automáticamente aceptables para publicar funcionalidades que dependan de ellas. Pueden permanecer como capacidades explícitamente no disponibles mientras no se anuncien ni se habiliten.

## Validación

- Java: 21.0.11.
- verifyDependencies --offline: PASS; las 13 dependencias obligatorias mantuvieron sus hashes fijados.
- clean build --offline: PASS; build completado con las regresiones.
- check --offline: PASS; las 35 suites existentes y el test task finalizaron correctamente.
- git diff --check: PASS.
- Verify-MixinTargets.ps1: PASS; 298 clases destino y nombres de métodos declarados. El script no certifica descriptors completos ni weaving runtime.
- Verify-SableBytecode.ps1: PASS; firmas de plot/chunk/level/pose y conversión cargada global-a-local.
- Verify-SableMountedSystems.ps1: PASS; identidad montada, propietario actual de Cleanup, rechazo de reemplazos y bindings Sable no ejecutables.
- Verify-ProjectExplosiveCompatibility.ps1: PASS; 55 verificaciones, 0 fallos.
- Verify-ProjectExplosiveInterception.ps1: PASS; 66 verificaciones, 0 fallos; estático.

El JAR construido es create-military-integration-0.1.0-dev.jar, 700.422 bytes, SHA-256 00A618C250A27BA354D3890B38711337FDAB9A0410C87683BDFD3E7E0B75A3B2.

Estas verificaciones no equivalen a arranque, aplicación runtime de mixins, QA jugable ni autorización de publicación.

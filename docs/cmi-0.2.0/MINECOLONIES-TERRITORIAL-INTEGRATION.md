# Integración territorial de MineColonies

## Alcance

La autoridad de territorio es el índice nativo de MineColonies por dimensión y chunk. La identidad exige ID, nombre, entrada propietaria única y UUID coincidente. El equipo se resuelve en FTB Teams al decidir cada operación. Se mantienen las configuraciones existentes `enablecolonyprotection = true` y `pvp_mode = false`. No se modifica la configuración instalada ni se desactiva la protección nativa.

Se verificaron las firmas del JAR fijado de MineColonies y de FTB Chunks con `javap`. La consulta individual usa `IColonyManager.getClaimData(dimension, ChunkPos)` sin cargar chunks. La consulta masiva del mapa copia las claves del índice nativo y no crea claims.

## Protección e interacción

| Operación | Política |
| --- | --- |
| Colocaciones múltiples | Cada posición se evalúa por separado. Las posiciones fuera de colonias no consumen el límite de 128 autorizaciones. Una posición protegida o indeterminada puede cancelar la operación completa. |
| Rotura y colocación | Permiso nativo específico, diplomacia actual y permiso FTB correspondiente si hay solapamiento. Los claims incompatibles o indeterminados se deniegan. |
| Interacción con bloques y entidades | Se consideran accesos a construcciones, bloques libres, elementos conmutables, contenedores, entidades, pociones y herramientas de escaneo según las ramas nativas. La excepción nativa no concede acceso FTB. |
| Recogida, descarte y fluidos | Se aplican los permisos nativos de recogida, descarte y recogida de fluidos. Al rechazar un descarte se devuelve el objeto al inventario. |
| Ataques a entidades | Se conservan las categorías nativas de ciudadano y otras entidades no hostiles y las restricciones de CMI. La protección de ciudadanos durante incursiones se conserva. |
| Explosiones | Se respetan las opciones nativas de explosión y se eliminan únicamente efectos restantes dentro de colonias. No se restauran listas filtradas por otros sistemas. Las protecciones específicas de CMI siguen aplicándose. |
| Coordenadas Sable | Las coordenadas internas no se interpretan como terreno físico. La capa no sustituye la autoridad de Sable Cleanup ni autoriza una operación montada. |

No se concede una excepción de edición por guerra. La posición del evento y las reglas nativas determinan qué colonia se consulta. La protección propia de FTB y de otros mods continúa activa.

Las protecciones propias de CMI no dependen de `enableColonyProtection`. La política nativa de explosiones `turnOffExplosionsInColonies` se conserva. La inspección del bytecode de `ColonyPermissionEventHandler` identificó `ArrowLooseEvent` con `Action.SHOOT_ARROW` como la comprobación de disparo a distancia pendiente. CMI la aplica en el servidor con la misma comprobación nativa de permisos, diplomacia y solapamiento FTB que las demás ediciones. No se afirman cubiertas acciones a distancia de otros mods sin contratos específicos.

## PvP y diplomacia

En el bytecode nativo, `pvp_mode` interviene en la excepción de incursiones de `checkEventCancellation`; no equivale por sí solo al permiso PvP de FTB Chunks. CMI aplica la política a ataques directos y a daño cuyo `DamageSource` atribuye la causa a un `ServerPlayer`, aunque la entidad directa sea un proyectil u otra fuente. La defensa territorial permite a un miembro efectivo de la colonia responder a un intruso de esa misma colonia cuando el intruso tiene hostilidad dirigida vigente y la política del equipo propietario es `DEFENSIVE`. La acción nativa `ATTACK_ENTITY` del defensor debe estar permitida. Si existe un claim FTB superpuesto, debe ser compatible y permitir PvP. Identidades contradictorias, territorios indeterminados y denegaciones nativas de FTB continúan bloqueando la acción. No se concede una excepción de incursión ni se altera `pvp_mode`.

## Mapa

El servidor envía nombres, centros y bordes reales de los chunks del índice nativo a jugadores con `MAP_BORDER`. El cliente dibuja los bordes sobre las teselas de FTB Chunks y muestra los nombres en los marcadores. Se respetan dimensiones y coordenadas negativas. No se crean claims, tickets ni consumo de cuota. La respuesta limita marcadores y bordes, omite datos no verificables y señala una instantánea incompleta si se supera el límite o falla la resolución. La API masiva nativa copia su índice antes de que CMI pueda comprobar su tamaño. La visualización y el orden de dibujo requieren QA de cliente.

El protocolo de payloads compartido se incrementó de `3` a `4` para que clientes y servidores negocien el formato territorial actualizado. La regresión territorial comprueba el número de protocolo y el round-trip de la respuesta con bordes.

## Reacreditación

La interacción original con la mano principal vacía y el jugador agachado solicita una comprobación en el servidor. Para construcciones de colonia se exige que la construcción cargada coincida con el registro nativo y con su propietario y permiso administrativo actual. El identificador administrativo versionado conserva dimensión y posición, y se invalida al observar una nueva colocación confirmada. No concede propiedad ni permisos operativos.

La reacreditación de otros componentes CMI queda pendiente hasta disponer de evidencia de propiedad independiente para cada clase. Los componentes que solo contienen `cmiOwner` o NBT histórico permanecen sin reacreditar. El marcador administrativo no sustituye las referencias operativas existentes. Una copia externa de NBT en la misma posición sin evento de colocación no puede distinguirse siempre de una restauración legítima. Las actuaciones montadas bloqueadas siguen bloqueadas.

Esta corrección no cambia la autorización PvP, la atribución de daño indirecto ni las comprobaciones de acciones a distancia. Las protecciones nativas de MineColonies permanecen habilitadas. Esas rutas no se consideran sustituidas ni aprobadas por el cambio de protocolo. No se añadieron métodos de reacreditación para componentes sin una fuente de propiedad independiente.

## Validación

Compilación Java 21 y regresiones focalizadas de colonias, territorios FTB, configuración y referencias montadas en modo offline. Las pruebas cubren colocaciones fuera y dentro de colonias, límites, fronteras, permisos y serialización. Son comprobaciones deterministas y de bytecode. No se ejecutó Minecraft. Quedan para QA el orden real de eventos, las interacciones, el mapa, la persistencia tras reiniciar, la sincronización de PvP y los escenarios de incursión y Sable.

En la corrección focalizada se ejecutaron `compileJava`, `mineColoniesTerritoryRegression` (79 aserciones más reacreditación), `ftbTerritoryRegression` (86 aserciones) y `ftbDiplomacyIntegrationRegression` (61 aserciones). La regresión de integración tenía expectativas obsoletas sobre protocolo `3` y dos payloads en cada dirección. Se actualizó para validar protocolo `4` y los tres payloads actuales en cada dirección. Las cuatro tareas pasaron con Java 21 y dependencias offline. `enableColonyProtection` no se consulta en las protecciones CMI. No se repitieron suites generales ni se inició Minecraft.

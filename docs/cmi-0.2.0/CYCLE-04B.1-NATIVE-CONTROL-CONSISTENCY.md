# CMI 0.2.0 — Cycle 04.B.1: Native Control Consistency

## Alcance y base

- Rama: `develop/cmi-0.2.0`.
- Baseline auditada: `7d69d8596e91336733940f081e03627e54beb458`.
- Alcance: ciclo de vida del Data Link nativo, vigencia de la red para CIWS/Radar Spear e interacciones contextuales.
- No se iniciaron Minecraft ni instancias de juego; no se modificaron KxCraft, Prism, mundos, dependencias ni `main`.
- El directorio preexistente `logs/` se preservó fuera del commit.

## Auditoría de Create: Radars 5.1.3

El JAR usado para compilar y auditar es `create_radar-5.1.3-1.21.1.jar`, SHA-256:

`F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25`

La inspección estática del artefacto confirmó estas API públicas:

- `RadarNetworkApi.getNetworkView(ServerLevel, BlockPos)` devuelve la vista vigente de la red.
- `RadarNetworkApi.getNetworkController(ServerLevel, BlockPos)` permite validar a qué controlador pertenece un radar.
- `RadarNetworkApi.getRadarPositions`, `getContacts`, `getSelectedContact`, `getSelectedTargetPosition`, `isLinked` e `isRadarLinked` están disponibles.
- `RadarNetworkView` expone `controllerPos()`, `radarPositions()`, `monitorPositions()` y `weaponEndpointPositions()`.
- `RadarDataLinkContext` aporta el nivel, jugador, stack del Data Link, posición del controlador seleccionado, endpoint y `selectedNetwork()`.
- Las registries públicas continúan siendo `RadarDataLinkRegistry` y `RadarDataLinkInteractionRegistry`.

La API no expone un UUID persistente de red. CMI identifica la asociación vigente mediante dimensión y posición del controlador nativo, y la valida contra la vista actual. La composición se vuelve a consultar cuando se crea y cuando se consume la vinculación; no se mantiene caché ni autoridad paralela. Los eventos de ciclo de vida no son necesarios para invalidar permisos: una referencia guardada deja de superar la consulta viva en cuanto cambia la asociación.

La implementación sigue exigiendo exactamente un radar físico. Una red vacía, indeterminada o con varios radares falla cerrada; no se escoge un endpoint arbitrariamente. Las API `getContacts` y `getSelectedContact` quedan identificadas para una futura adaptación de consumidores a contactos de redes múltiples, dentro de los ciclos 05/06.

## Cambios implementados

### Asociación nativa y autoridad vigente

Se añadió `NativeRadarNetworkBinding` como contrato común. Guarda junto a las referencias CMI existentes la posición del controlador en `cmiRadarNetworkControllerPosition`. Para aceptar una asociación, verifica en el hilo del servidor:

1. Que las posiciones del controlador y del radar ya estén cargadas; no solicita carga de chunks.
2. Que el controlador y el radar sean los tipos actuales esperados.
3. Que la vista nativa actual corresponda al controlador guardado y contenga exactamente el radar vinculado.
4. Que `getNetworkController` confirme la asociación del radar con ese controlador.
5. Que dimensión, dueño vigente y estado de ejecución del radar sigan siendo válidos en las comprobaciones existentes.

`CiwsCoordinator.bindRadar` y `RadarSpearAutomation.bindRadar` reciben la vista nativa seleccionada, validan ambos extremos antes de escribir y conservan la posición del radar para los consumidores actuales. Sus rutas `binding()` exigen la pertenencia actual a la red antes de usar ese radar. Por ello, separar o mover el controlador, desvincular el radar, cambiar la composición o reemplazar los bloques revoca la autoridad efectiva en la siguiente evaluación. Los bloqueos y locks existentes se limpian cuando las rutas de automatización reciben una asociación inválida.

Los datos físicos antiguos que carecen de `cmiRadarNetworkControllerPosition` permanecen almacenados, pero no autorizan CIWS ni Radar Spear. Para volver a utilizarlos se debe efectuar una nueva vinculación con Data Link. No se borraron NBT ni referencias históricas.

### Sesión de vinculación

La selección temporal conserva jugador, dimensión, controlador y su instancia, autorización, mano exacta, referencia al stack exacto y vencimiento. Se limita a una selección por jugador, con TTL de 600 ticks y máximo de 1.024 sesiones.

- Un nuevo controlador reemplaza la selección anterior.
- Una interacción cancelada, denegada, con otra herramienta o con otro objeto invalida la selección; la interacción del segundo endpoint CMI la conserva hasta validar el callback.
- Agacharse con Data Link limpia el estado asociado a la cancelación de la selección nativa.
- El callback compara la selección nativa, la mano/stack aún sostenidos, el jugador, la dimensión, el controlador y las dos autorizaciones actuales.
- El tick del jugador elimina sesiones vencidas, con stack/mano reemplazados o cuyo controlador ya no sea la misma instancia cargada. Logout y parada de servidor vacían las referencias restantes.
- Un callback fuera del hilo del servidor se rechaza antes de retirar o alterar el estado compartido.

El callback consume la selección al intentar vincular. Ante fallo, el jugador debe seleccionar de nuevo; así se evita reutilizar una sesión antigua.

### Interacciones y comportamiento de Create

`NativeBlockControls.rightClick` consulta la cancelación previa y los estados `TriState.FALSE` de uso del bloque y del objeto antes de actuar. Procesa solo la mano principal para evitar que el doble evento de ambas manos alterne dos veces el estado. La escritura continúa restringida al servidor; las acciones válidas reautorizan dueño y componente antes de persistir.

El comportamiento CIWS usa un `BehaviourType` privado (`cmi_ciws_mode`) y reemplaza únicamente una instancia anterior de ese mismo tipo. La inspección de Create 6.0.10 confirmó que `BlockEntityBehaviourEvent.attach()` inserta en un mapa por tipo, por lo que compartir el tipo estándar de `ScrollValueBehaviour` podría sustituir otro control. El manejador de entrada y el renderer de valores recorren los comportamientos de tipo apropiado; el tipo propio evita la colisión del mapa. `CompactCannonMountBlockEntity.addBehaviours()` en el JAR fijado está vacío.

En WariumCE 1.0.4, el hardpoint Radar Spear implementa `useWithoutItem()` y llama a `HardpointReloadProcedure`; no se intercepta la interacción vacía utilizada para recargar. La acción CMI de Radar Spear requiere la llave inglesa y se limita a esos bloques. Los bytecodes inspeccionados de los bloques Radar Spear no muestran una implementación de la interfaz de bloque `IWrenchable`; aun así, la preservación efectiva del orden de interacción y de la recarga requiere validación dentro del juego, que no se ejecutó.

## Comandos transitorios

Se conserva el inventario de exactamente los dos comandos previamente autorizados; no se agregaron comandos:

- `/cmi interceptor`: deuda temporal para monturas CBC/Neo Warfare. El Ciclo 05 `CBC-INTEGRATION` debe sustituirlo, priorizando deducción desde munición y buscador, y retirarlo.
- `/cmi heat`: deuda térmica. El Ciclo 09 `SABLE-INTEGRATION` debe sustituirlo tras investigar fuentes térmicas originales en los ciclos 05/06. No se simula calor ni se convierten datos históricos no acreditados en autoridad.

La versión final debe contener cero comandos de CMI.

## Regresiones deterministas

Se mantuvieron las 27 suites registradas en `check`; `NativeControlsIntegrationRegression` ahora ejecuta 31 aserciones. Las nuevas comprobaciones ejercitan las políticas usadas en producción para:

- mismo/diferente jugador, dimensión y controlador;
- red sin radar, con varios radares o con el radar esperado;
- vencimiento, cambio de mano/stack/herramienta;
- eventos cancelados y estados de uso denegado;
- una sola mano de control;
- validación de membresía vigente en ambos consumidores y persistencia del controlador.

La compilación y estas regresiones son evidencia determinista de política y cableado; no son pruebas de registro real de la API, interfaz visual, interacción, sincronización ni revocación observada en un servidor Minecraft.

## Validación

| Comprobación | Resultado |
|---|---|
| `verifyDependencies --offline` con las rutas fijadas del candidato KxCraft | PASS |
| `clean build --offline` | PASS |
| `check --offline` | PASS; 27 suites, incluida la suite nativa ampliada a 31 aserciones |
| `git diff --check` | PASS |
| Arranque/validación runtime en Minecraft | No ejecutado por la restricción del ciclo |

No se modificaron mixins; no aplica una actualización de descriptores. Se inspeccionaron las firmas de los puntos de extensión de Create y las API de Radars contra los JAR fijados, pero esa inspección no verifica su registro efectivo dentro del juego.

## Artefacto

- JAR: `create-military-integration-0.1.0-dev.jar`
- Tamaño: 473.702 bytes.
- SHA-256: `CE90A7C820BD7CD80E287C607E4D5378FA2C8D738BA6CCCAE9E32852AD3F2602`.

## Limitaciones pendientes

- Los sistemas actuales siguen consumiendo un radar físico individual; no se implementó selección ni agregación de contactos de varios radares.
- Los enlaces físicos guardados antes de esta revisión requieren volver a establecerse para guardar el controlador de red.
- La experiencia real de selección/cancelación del Data Link, el orden de eventos de Create, las interacciones del wrench, la recarga Warium, la sincronización y la revocación observada requieren pruebas runtime, que siguen pendientes.

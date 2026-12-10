# CMI 0.2.0 — Ciclo 09.B: consistencia de sistemas montados

## Dictamen

**GO para los contratos estáticos y la validación administrativa dentro del alcance de 09.B.** Las referencias de CIWS y Radar Spear sobre Sable siguen siendo exclusivamente informativas y no ejecutables. No se habilita actuación militar Sable ni se certifica compatibilidad jugable; la validación runtime corresponde al Ciclo 10.

La identidad de un componente complementa la ubicación, pero no es por sí sola autoridad. Cada lectura de autoridad exige además la instancia cargada actual, familia y dimensión coincidentes, propietario confirmado actual de Sable Cleanup y la autorización operativa que corresponda. Los componentes o las transiciones sin evidencia suficiente permanecen bloqueados.

## Cambios

- `MountedComponentIdentity` introduce identidad CMI v1 en los datos persistentes del BlockEntity: versión, UUID aleatorio, dimensión y familia registrada. Solo admite lecturas completas y conocidas; rechaza UUID cero, datos malformados, familia o dimensión discordantes y versiones desconocidas. La resolución nunca crea ni completa identidad histórica.
- El listener de colocación espera al despacho del evento y difiere la confirmación un tick. Revalida cancelación, chunk ya cargado, posición, bloque e instancia Java exacta. En el servidor y después de aceptar la colocación autenticada, invalida metadata CMI copiada de la instancia reemplazada y captura un UUID nuevo. El rechazo no genera una identidad nueva. Los campos ajenos de `NeoForgeData` se conservan.
- `MountedBlockReference` persiste, junto a dimensión, UUID de subnivel y posición local, UUID/familia de componente y snapshot del UUID de propietario confirmado. Las referencias Sable antiguas sin esos campos todavía pueden servir para inspección de ubicación, pero no proporcionan Actor ni autorizan escritura. Campos parciales, contradictorios, malformados o con UUID cero se rechazan.
- `currentSableComponent` resuelve solo plots y chunks ya disponibles, lee la identidad existente y consulta Sable Cleanup en el hilo del servidor. Nunca consulta `CmiData` como fuente de propiedad ni repara identidad. El propietario se vuelve a comprobar cuando una referencia se usa.
- `NativeConfigurationService.authorize` rechaza referencias Sable sin identidad y compara la referencia guardada con el componente y la identidad actuales antes de decidir la autorización. La sustitución, cambio de propietario, dimensión, familia o UUID invalida la operación.
- Los enlaces de inspección de CIWS y Radar Spear requieren identidad y propietario confirmados para ambos extremos. Sus flags siguen escribiéndose como `false`; las rutas de ejecución continúan bloqueadas. Better Missiles también usa la resolución actual al construir una referencia Sable. Ninguna integración amplía adquisición, daño o neutralización.

## Identidad y persistencia

La propiedad de subniveles continúa perteneciendo exclusivamente a Sable Cleanup. Solo `ASSEMBLED` y `REPORTED` producen identidad de propietario confirmada; las fuentes provisionales no se promueven. `SableOwnershipAdapter.resolve` vuelve a consultar `SableCleanupApi.getOwner` y no mantiene una base paralela.

La identidad v1 se almacena en el compuesto persistente del BlockEntity. En el formato serializado completo de NeoForge está bajo `NeoForgeData`; los campos de raíz del NBT no se aceptan como identidad CMI. La regresión usa un fixture con esa estructura y llama a los mismos lectores de producción.

| Transición acreditada por inspección estática | Evidencia | Tratamiento CMI |
|---|---|---|
| Colocación autenticada de componente admitido | `EntityPlaceEvent`; callback diferido y revalidación de objeto, bloque y posición | Se captura identidad nueva solo tras confirmar la instancia actual. |
| Reemplazo normal por colocación de jugador en la misma posición | Nueva instancia observada por el evento de colocación | Se invalida la identidad CMI provisional y se emite un UUID distinto tras la aceptación. La referencia anterior deja de coincidir. |
| Guardado/carga de plot Sable | `ServerLevelPlot.save/load` usa el NBT de BlockEntities del chunk | La identidad persistente puede sobrevivir descarga y recarga; propietario y plot se consultan de nuevo. |
| Ensamblaje/movimiento de subnivel | `SubLevelAssemblyHelper.moveBlocks` transfiere metadata completa al BE de destino | El dato de identidad acompaña la transferencia; la referencia sigue ligada a su posición local y se vuelve a resolver mediante plot/pose actuales. |
| Recarga Radar Spear cargado/vacío de Warium | `HardpointReloadProcedure` transfiere NBT completo entre ambos estados | Ambos tipos comparten una familia CMI solo para esta transición verificada. |
| Subnivel eliminado, chunk no cargado, pose inválida o dimensión no disponible | APIs exactas de resolución de Sable, sin carga forzada | No se resuelve y la operación queda denegada. |
| Componente antiguo sin identidad o con formato parcial/desconocido | No hay evidencia persistente v1 validable | No se asigna identidad por coordenada ni por primera interacción; se mantiene bloqueado. |

La identidad no valida la continuidad por sí sola. Si un flujo externo copia deliberadamente todos los campos persistentes fuera de los eventos/transiciones inspeccionados, no existe un registro global CMI que permita detectar duplicados. Esos flujos no quedan acreditados por este cambio y requieren QA/evidencia específica antes de confiar en ellos. Las rutas montadas permanecen no ejecutables, por lo que esta limitación no concede actuación.

## Integraciones montadas y límites

| Consumidor | Contrato actual | Estado |
|---|---|---|
| `MountedBlockReference` | UUID de subnivel, posición local, identidad/familia/dimensión del BE y propietario Cleanup confirmado | Referencia se invalida ante ausencia o discrepancia. Resolver ubicación por sí solo no autoriza. |
| `NativeConfigurationService` | Revalida jugador, hilo, dimensión, rango, instancia actual, identidad y propietario en cada escritura | Referencia heredada o reemplazada denegada. No se añade una pantalla/ruta de configuración. |
| `CiwsCoordinator.bindSableRadar` | Ambos endpoints cargados, tipo reconocido, identidad persistida y propietarios confirmados | Guarda referencia para inspección; `cmiCiwsSableBindingExecutable=false`; CIWS montado sigue bloqueado. |
| `RadarSpearAutomation.bindSableRadar` | Hardpoint y radar resueltos bajo el mismo contrato de identidad y propiedad | Guarda referencia para inspección; `cmiRadarSableBindingExecutable=false`; lanzamiento/automatización Sable siguen bloqueados. |
| `BetterMissilesNativeControls` | Referencia Sable solo mediante `currentSableComponent`; no recupera autoridad por posición | Se conserva el bloqueo Sable. |
| Create: Radars / Warium / Air War | Se conservan sus contratos terrestres y de ciclo de vida aprobados | No se crea una asociación de red, control ni autorización ejecutable para Sable. |

El cambio no toca la física, el ensamblaje, constraints, substeps, UDP, tickets de chunks ni las dependencias. La matriz amplia de coordenadas, propiedad y sistemas de 09.A permanece en [CYCLE-09A-SABLE-NATIVE-CONTRACTS.md](CYCLE-09A-SABLE-NATIVE-CONTRACTS.md).

## Actualización de `Verify-SableMountedSystems.ps1`

Se reemplazaron expectativas históricas por aserciones sobre el contrato vigente; no se omitieron comprobaciones para obtener PASS.

| Aserción anterior obsoleta | Cobertura vigente y motivo |
|---|---|
| Create: Radars 0.4.9.4 | Exige el nombre fijado `create_radar-5.1.3-1.21.1.jar` y compara el SHA con `dependency-hashes.properties`. |
| `MountedSystemCommands.java` y handlers retirados | Verifica que el archivo no reaparezca y que el registro CMI conserva únicamente el `/cmi heat` transitorio autorizado. |
| `sableActor()`, `cmiOwner`/`CmiData.ship()` como propiedad montada | Verifica la resolución actual mediante `SableOwnershipAdapter`, evidencia `CombatServices.identityConfirmed`, identidad/familia del BE y propietario vinculado; prohíbe `CmiData` en `MountedBlockReference`. |
| Firmas de bindings antiguos | Comprueba ambos endpoints mediante `currentSableComponent`, rechazo de identidad reemplazada y escritura del flag ejecutable en `false`; también rechaza una escritura `true`. |
| Expectativas de métodos compilados retirados | Inspecciona el JAR CMI nuevo para verificar `MountedComponentIdentity` y métodos actuales de `MountedBlockReference`. |
| Cobertura antigua de coordenadas/ticking/fuego | Conserva hashes, firmas Sable, traducción plot-local → almacenada → pose vigente, consulta sin carga, restricciones de ticking, transferencia NBT de Warium y la ruta de fuego de Warium limitada a `ServerLevel`. |

Los verificadores separados siguen cubriendo el SHA y contrato de Sable Cleanup, firmas y resolución de plot. La inspección del JAR es estática; no demuestra weaving de mixins ni ticking/ensamblaje runtime.

## Regresiones

Se ampliaron las suites existentes, sin retirar cobertura:

- `MountedBlockReferenceRegression`: serialización de referencia ligada, UUID/propietario, rechazo de datos parciales/cero/desconocidos/malformados, identidad ligada a dimensión/familia/posición, invalidez por reemplazo, fixture de NBT completo con `NeoForgeData`, conservación de campos ajenos, familia compartida exclusivamente para la recarga Warium y coordenadas/pose Sable.
- `NativeConfigurationRegression`: exige identidad Sable ligada antes de autorizar y confirma rechazo de referencias históricas de ubicación solamente y de componente reemplazado.
- `SableOwnershipAdapterRegression`: confirma que las rutas actuales no usan la antigua consulta de coordenadas como autoridad de configuración.
- `Verify-SableMountedSystems.ps1`: verifica artefactos exactos, miembros/descriptores, implementación compilada, captura confirmada, revalidación, propiedad Cleanup y bloqueo de actuación montada.

Las regresiones son deterministas y estructurales. No equivalen a pruebas jugables de ensamblaje, transferencia, recarga, sincronización de menús, movimiento, cambios de propietario ni eventos de colocación reales.

## Validación y QA pendiente

Java 21.0.11. Validaciones estáticas y deterministas sobre el artefacto recién compilado:

| Verificación | Resultado | Alcance |
|---|---|---|
| `verifyDependencies --offline` | PASS | 13 dependencias fijadas y hashes existentes, sin cambios de dependencia. |
| `clean build --offline` | PASS | Compilación y 35 suites de regresión existentes; se ejecutaron nuevamente todas. |
| `check --offline` | PASS | 35 suites registradas. |
| `Verify-MixinTargets.ps1` | PASS: 298 clases | Resuelve destinos y nombres de métodos; no certifica aplicación runtime ni descriptores completos. |
| `Verify-SableBytecode.ps1` | PASS | Firmas de plot/chunk, transformaciones y consulta de chunk-holder; no ejecuta Sable. |
| `Verify-SableMountedSystems.ps1` | PASS | Hashes, firmas, persistencia, identidad/propietario actuales y bloqueos de ejecución. Inspección estática. |
| `Verify-ProjectExplosiveCompatibility.ps1` | PASS: 55 | Opcionalidad y contratos PE existentes; sin prueba runtime. |
| `Verify-ProjectExplosiveInterception.ps1` | PASS: 66 | Descriptores/políticas PE existentes; sin prueba runtime. |
| `git diff --check` | PASS | Sin errores de whitespace. |

El artefacto final y su SHA-256 se informan en la entrega; no se instaló ni publicó.

JAR local verificado: `create-military-integration-0.1.0-dev.jar`, 703.413 bytes, SHA-256 `B0F2C7500262FD290DE6449CD69975DE495FE63C863E70411C8762114EB51F33`.

El Ciclo 10 debe probar en entorno aislado colocación y cancelación, reemplazo de igual tipo/posición, descarga/recarga, ensamblaje/desensamblaje, recarga del hardpoint Warium, eliminación de subnivel, cambios de propietario, chunks ausentes, dimensión y pose. Debe verificar además que los flags no ejecutables impiden cualquier actuación. No se inició Minecraft para este ciclo.

**Dictamen de cierre:** GO para contratos y verificaciones estáticas de 09.B; NO-GO para actuación militar montada o compatibilidad jugable hasta autorización y QA runtime posteriores. No se inicia 09.C.

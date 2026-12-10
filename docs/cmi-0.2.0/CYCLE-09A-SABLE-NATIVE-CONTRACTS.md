# CMI 0.2.0 — Ciclo 09.A: contratos nativos de Sable

## Alcance y dictamen

- Rama: develop/cmi-0.2.0.
- Baseline auditada: 0c3c56cc58d4e8363708836e058f40cff2930372.
- Resultado: auditoría estática de contratos existentes; no se modificó código de producción ni la física de Sable.
- No se inició Minecraft. No se modificaron el servidor, mundos, KxCraft ni PrismLauncher.
- Sable Cleanup sigue siendo la única autoridad de propiedad de subniveles. Este informe no habilita ninguna actuación montada que hoy esté bloqueada.

**Dictamen 09.A:** GO para cerrar la auditoría estática dentro del alcance autorizado, con las limitaciones indicadas. **NO-GO para habilitar actuación militar Sable** hasta resolver la identidad de instancia de los endpoints y completar la validación de QA autorizada. El verificador histórico Verify-SableMountedSystems.ps1 tiene expectativas obsoletas y falla; se conservó intacto y el fallo se reporta expresamente.

## Artefactos y contratos fijados

| Artefacto | Identidad / versión | SHA-256 | Verificación |
|---|---|---|---|
| sable-neoforge-1.21.1-2.0.6.jar | Sable 2.0.6 | 9C199157843BF953A47DFF625FC5BB41C01A90538D35AD18E6996BBCB8A617C2 | Coincide con dependency-hashes.properties; Verify-SableBytecode pasó. |
| Sable_Cleanup_0.4.0.jar | Sable Cleanup 0.4.0 | 3FDA7E5BC60FD6123025AEBBAD342A82A57789373073F5C848D7649BA4A56964 | Coincide con dependency-hashes.properties y el fixture. |
| create-aeronautics-bundled-1.21.1-1.3.2.jar | Aeronautics 1.3.2, artefacto del perfil para auditoría | A3F330D4757640F8715D991A43EEDB826E4D0E51558D859C843AE6693BD35F1E | Inspección estática; no se incorpora como dependencia CMI. |
| aeronautics-neoforge-1.21.1-1.3.2.jar anidado | Aeronautics 1.3.2 | 97FBF1E27F38674145B8521B140613DC8258BEA7EFCA456DC2686E22BD683933 | Extraído solo a un directorio de auditoría ignorado. |

La verificación de dependencias fijadas conserva las 13 dependencias obligatorias de producción. Aeronautics se examinó desde el JAR empaquetado del perfil y no se agregó a dependency-hashes.properties ni al classpath de producción de CMI.

La metadata del JAR anidado declara modId aeronautics, Minecraft 1.21.1, NeoForge desde 21.1.228, Create desde 6.0.10, Sable [2.0.0, 3.0.0) y simulated desde 1.3.2. Los objetivos del perfil (NeoForge 21.1.265, Create 6.0.10, Sable 2.0.6) caen en esos rangos estáticos. Eso no demuestra por sí solo compatibilidad funcional ni carga correcta de mixins.

### API de Sable verificada

La inspección de bytecode contra Sable 2.0.6 y Verify-SableBytecode confirma los contratos usados por CMI:

- SubLevelContainer.getContainer(ServerLevel) devuelve ServerSubLevelContainer; getSubLevel(UUID) devuelve SubLevel; getAllSubLevels() devuelve List; getPlot(ChunkPos) devuelve LevelPlot.
- LevelPlot.toGlobal(ChunkPos), toLocal(ChunkPos), contains(ChunkPos) y getChunk(ChunkPos) exponen la conversión, límites y acceso al chunk del plot.
- SubLevelAccess.logicalPose() devuelve Pose3dc; Pose3dc.transformPosition(Vec3) transforma una posición.
- La verificación también examinó la conversión de chunks del plot y la consulta al chunk-holder. No se solicita un chunk ni se usa un ticket de CMI.
- Sable Cleanup expone SableCleanupApi.getOwner(ServerLevel, UUID): Optional<SubLevelOwner>, con playerId, name y source; también expone SubLevelOwnerChangedEvent con nivel, UUID, propietario anterior y propietario nuevo. CMI consulta la API; no llama setOwner.

## Matriz de coordenadas

| Espacio | Identidad persistida | Conversión y validación | Uso permitido |
|---|---|---|---|
| Mundo normal | Dimensión + BlockPos física | Exige dimensión cargada, chunk ya cargado, BE vigente y posición exacta. Rechaza una posición que cae dentro de un plot Sable. | Consultas FTB/MineColonies y componentes terrestres. |
| Plot Sable | Dimensión + UUID de subnivel + BlockPos local | Comprueba subnivel activo/no eliminado y UUID exacto; valida X/Z no negativos, altura Y del mundo, plot.contains y aritmética dentro de Int. Convierte el chunk local con plot.toGlobal; obtiene el chunk ya disponible del plot; comprueba nivel y posición almacenada; el centro físico se obtiene transformando el centro de la posición almacenada con la pose vigente. | Resolver componente Sable actual y calcular su posición física para controles administrativos acotados. |
| Posición almacenada del plot | Chunk global del plot + coordenadas de bloque | Es una coordenada de almacenamiento interna. No es una BlockPos física de terreno. | Acceso interno al BE del plot solamente. |
| Referencia local CMI | WORLD o SABLE, dimensión, posición y, para SABLE, UUID del subnivel | Deserialización valida tipo, dimensión y presencia/ausencia coherente del UUID. La resolución se ejecuta en el hilo del servidor y captura fallos como referencia no resuelta. | Referencia tipada; no constituye por sí sola autorización. |

Para corredores, FTB Chunks solo debe recibir posiciones físicas resueltas. CMI usa CombatServices.sableSubLevelAt para reconocer posiciones de subniveles y excluirlas de la ruta de territorio terrestre. Una posición local o almacenada del plot no debe pasarse a FTB como si fuera ubicación mundial.

## Matriz de propiedad e identidad

| Evidencia de Sable Cleanup | Clasificación CMI | Autoriza Actor |
|---|---|---:|
| ASSEMBLED + UUID válido | Confirmada | Sí, mientras la resolución actual siga confirmándola. |
| REPORTED + UUID válido | Confirmada | Sí, mientras la resolución actual siga confirmándola. |
| INHERITED + UUID | Provisional | No. |
| MACHINE_PLACER + UUID | Provisional | No. |
| GUESSED + UUID | Provisional | No. |
| Registro ausente, UUID nulo, fuente nula/desconocida, API no disponible | Desconocida | No. |

SableOwnershipAdapter consulta Sable Cleanup en cada resolución de autoridad en el hilo del servidor; no crea un registro paralelo ni transforma una etiqueta de nombre en identidad. El IFF nativo de un ordenador balístico solo se conserva cuando su propietario UUID coincide con el propietario confirmado de Cleanup. Una contradicción elimina la autoridad del Actor.

CombatServices.actor(level, position) detecta primero si la posición pertenece a un subnivel Sable y resuelve Cleanup; no usa una reclamación de coordenadas CMI como sustituto. CombatServices.confirmedIdentity vuelve a consultar la propiedad actual para identidades de plataforma activas. Las atribuciones históricas de lanzamientos son una identidad distinta y no deben reemplazarse por la propiedad actual de la plataforma.

SubLevelOwnerChangedEvent invalida los snapshots de contactos del nivel en el hilo del servidor cuando cambia el registro. Es una invalidación de caché, no la fuente de autoridad: decisiones finales vuelven a resolver la identidad.

## Referencias y ciclo de vida de componentes

MountedBlockReference tiene dos variantes explícitas y rechaza combinaciones incoherentes. resolve requiere el hilo del servidor, resuelve la dimensión actualmente disponible, no fuerza chunks y devuelve vacío si el subnivel, plot, chunk o BE no se pueden acreditar. Un BE eliminado, de otra dimensión, en otra posición o no vigente no se considera resuelto. Las excepciones de resolución fallan cerradas.

NativeConfigurationService revalida el jugador conectado, la dimensión, la distancia, el propietario confirmado, los datos de propietario, el tipo de componente y la identidad de la instancia esperada antes de escribir. Una escritura de configuración no se autoriza por NBT enviado desde el cliente.

**Limitación a resolver antes de cualquier actuación montada:** la referencia persistida identifica el subnivel y la posición local, pero no lleva un token persistente de instancia del BlockEntity. La autorización de configuración de una operación viva sí compara la instancia esperada con el BE resuelto; sin embargo, una referencia guardada puede volver a resolver otro BE del mismo tipo que sustituya al original en la misma coordenada. Las vinculaciones CIWS y Radar Spear Sable actuales se marcan explícitamente como no ejecutables, así que este límite no les concede actuación hoy. Antes de hacer ejecutables las referencias en 09.B/09.C, se debe acreditar la identidad del endpoint en el instante de acción y rechazar reemplazos; no restaurar autoridad por coordenada.

| Transición | Evidencia disponible | Política CMI |
|---|---|---|
| Ensamblaje / carga / recarga | UUID de subnivel, objeto activo, pose/plot y Cleanup actuales | Resolver de nuevo; ninguna autorización permanente se deriva de la coordenada. |
| Desensamblaje / retirada | Subnivel ausente o marcado removed | Referencia no resuelta; operación denegada. |
| Chunk o dimensión no disponible | API/level/chunk no resoluble sin carga | Operación denegada; no ticket ni carga forzada de CMI. |
| Reemplazo del BE en configuración | Comparación de la instancia vigente con la instancia esperada | Escritura denegada. |
| Reemplazo en la misma posición usando una referencia persistida | No hay token estable de instancia en MountedBlockReference | Limitación previa a actuación; rutas Sable siguen no ejecutables. |
| Cambio de propietario | Consulta fresca de Cleanup y evento de invalidación de contactos | Identidad anterior no autoriza la nueva operación. |

## Integraciones existentes que dependen de Sable

| Sistema | Evidencia / comportamiento actual | Estado |
|---|---|---|
| CBC / Neo Warfare, incluidos CIWS compactos | Los componentes terrestres usan su propiedad acreditada; bindSableRadar comprueba dos endpoints resueltos y propietarios Cleanup iguales, pero persiste cmiCiwsSableBindingExecutable=false. enableError rechaza monturas de plot. | Referencia administrativa no ejecutable; operación bloqueada. |
| Warium Radar Spear | bindSableRadar valida hardpoint y radar cargados, perfiles/auto compatibles y propietario Cleanup igual; guarda cmiRadarSableBindingExecutable=false. Rutas de disparo y daño Sable continúan bloqueadas. | No habilita radar, lanzamiento ni efecto. |
| Better Targeting | Adaptador y resolución final usan referencias de entidades/contactos y verificaciones CMI vigentes; componentes Sable como plataforma armada no se presentan aquí como controlador ejecutable. | No se acredita control de monturas Sable. |
| Create: Radars | El binding de red exige controlador/radar físicos cargados y red nativa de un radar, propietario vigente e identidad de emisor. | No existe asociación ejecutable de consumidor montado Sable; no se inventa una. |
| Better Missiles | Sus controles nativos validan componentes terrestres y rechazan referencias montadas no compatibles. | Sable no habilitado. |
| Project: Explosive | El mod sigue opcional; no se identificó una ruta aprobada que convierta una posición de plot en permiso de efecto. | No hereda autoridad por subnivel; se conservan bloqueos. |
| Create: The Air War | Los vínculos administrativos de endpoints terrestres tienen ciclo de vida propio. No son referencias de sensores ni dan autoridad sobre plots Sable. | No se extiende a Sable. |
| Sable First Hit / Radar Spear estructural | La política existente mantiene bloqueos conservadores de terreno reclamado y referencias no acreditadas; no convierte la propiedad del sistema en autorización general sobre el plot. | Sin nueva actuación Sable. |

La presencia de una integración terrestre, una clase compartida o un UUID de plot no acredita compatibilidad montada. Las filas describen comprobaciones estáticas y no aplicación runtime de mixins.

## Aeronautics 1.3.2

El JAR de perfil contiene un JAR anidado de Aeronautics. Sus metadatos apuntan a Create y Sable en rangos compatibles con el perfil fijado, y declara modId aeronautics. El mixin SubLevelAssemblyHelperMixin interviene needsBitSet y moveOtherStuff para considerar globos próximos durante ensamblaje; SableCommonEventsMixin conecta eventos de cambio de bloque con la lógica de globos. BalloonSubLevelObserver elimina registros de globos cuyo controllerPos cae dentro del plot removido. SavedBalloon persiste bounds, controllerPos y gasData mediante Codec.

Estos contratos pertenecen al ciclo de vida de globos de Aeronautics. No acreditan propietario del jugador, identidad de un componente CMI ni continuidad de un endpoint militar. CMI no escribe ni lee BalloonMap como autoridad, no añade dependencia obligatoria y no cambia el ensamblaje de Aeronautics.

## Protecciones territoriales, estabilidad y límites

- FTB Chunks, FTB Teams y MineColonies conservan sus rutas independientes. No se añade una excepción de guerra ni se transforma la propiedad de un subnivel en permiso de daño o neutralización.
- Para territorio terrestre, las consultas usan BlockPos físicas validadas y chunks ya cargados. Un plot no resuelto, transformada no finita, UUID inexistente o API no disponible no se traduce en territorio libre.
- No se hacen escaneos globales, tickets, tareas periódicas ni llamadas desde ejecutores asíncronos para resolver autoridad. Consultas a Sable/Cleanup permanecen en el hilo del servidor.
- CombatServices guarda snapshots temporales de contactos por nivel; los cambios de Cleanup los invalidan. La identidad de autorización se vuelve a resolver antes de la decisión final.
- No se modificaron substeps, UDP, constraints, pose, colisiones ni los JAR de Sable, Cleanup o Aeronautics.
- La auditoría estática no prueba descarga/recarga jugable, sincronización entre lados, geometría física de la pose, orden real de callbacks, weaving de mixins o liberación de recursos en un servidor activo.

## Configuración y firma térmica

El registro Brigadier vigente contiene solo /cmi heat, restringido a permiso 2. No se creó un comando nuevo. NativeConfigurationService.persistThermalSignature autoriza al jugador conectado que es propietario confirmado del subnivel cargado, comprueba distancia y vuelve a consultar el propietario antes de persistir. CmiData conserva el conjunto de UUID calientes en SavedData bajo hot y preserva los registros históricos al guardar/cargar.

La firma manual es un estado transitorio de compatibilidad, no una medición física. No se encontró una fuente de temperatura de Aeronautics/Sable cuya procedencia y relación con un subnivel estén acreditadas. El tag shupapium:warm de CBC Warium clasifica tipos de entidades y no demuestra temperatura de una plataforma Sable. Se conserva la configuración y los datos históricos; no se marca caliente a todo vehículo ni se migra/elimina información. El ciclo responsable de retirar /cmi heat debe esperar contrato térmico Sable verificable; 09.A no implementa sustitución.

## Verificadores y regresiones

| Verificación | Resultado | Alcance |
|---|---|---|
| Hashes de las 13 dependencias obligatorias | PASS | verifyDependencies --offline con los directorios fijados; Aeronautics sigue siendo artefacto de auditoría opcional. |
| Verify-SableBytecode.ps1 | PASS | Firmas fijadas, conversión global/local de chunks y búsqueda del chunk-holder; análisis estático, sin inicializar Sable ni geometría runtime. |
| Verify-SableMountedSystems.ps1 | FAIL por contrato del verificador obsoleto | El script exige create-radars-0.4.9.4.jar, mientras el pin vigente es create_radar-5.1.3-1.21.1.jar; también requiere src/main/java/local/cmi/MountedSystemCommands.java, eliminado cuando se retiraron esos comandos. No se modificó ni debilitó el verificador. Debe actualizarse en un cambio de herramientas con sus aserciones antiguas sustituidas por contratos vigentes, antes de depender de él para aceptar un ciclo de actuación montada. |
| Verify-MixinTargets.ps1 | PASS | 298 clases objetivo y nombres de métodos declarados; no certifica weaving ni descriptores completos en runtime. |
| Verify-ProjectExplosiveCompatibility.ps1 | PASS: 55 comprobaciones | Contratos opcionales e integración compilada; no prueba de runtime. |
| Verify-ProjectExplosiveInterception.ps1 | PASS: 66 comprobaciones | Descriptores y políticas del artefacto fijado; no prueba de runtime. |
| clean build --offline | PASS | Compilación y las 35 suites deterministas completadas. |
| check --offline | PASS | Las 35 suites existentes pasaron. |
| git diff --check | PASS | Sin errores de whitespace. |

No se debilitará el verificador histórico para obtener PASS. La discrepancia se limita a sus expectativas fijadas antiguas; no es evidencia de que las API actuales de Sable 2.0.6 hayan fallado. Aun así, un verificador que no corresponde al estado vigente no puede certificar los contratos montados actuales.

## Propuesta acotada para 09.B y 09.C

1. Antes de permitir que cualquier binding Sable actúe, identificar el endpoint actual además de su coordenada: validar dimensión, UUID del subnivel, pertenencia vigente al plot, pose física finita, clase/estado y una identidad de instancia que cambie tras sustitución. Si no puede acreditarse, mantener el binding no ejecutable.
2. Revalidar propietario Cleanup, referencia, política territorial y protecciones independientes inmediatamente antes de la acción; no reutilizar snapshots como permiso ni propagarlo a todo el plot.
3. Definir para cada callsite una conversión explícita plot-local → chunk almacenado → posición física, y consultar FTB/MineColonies solo con la posición física validada; fallar cerrado ante cualquier ambigüedad.
4. Investigar fuentes térmicas Sable/Aeronautics en el ciclo asignado antes de retirar /cmi heat. No inferir temperatura desde el IFF, una etiqueta genérica de entidades o la mera presencia de un globo.
5. Actualizar Verify-SableMountedSystems para los pins actuales y las rutas de producción actuales sin borrar su cobertura de no ejecución, propiedad y geometría.

## QA runtime pendiente

Ciclo 10 debe validar, en un entorno aislado: montaje/desmontaje, chunks cargados y descargados, eliminación de subnivel, reemplazo de componente en la misma coordenada, cambio de propietario, dimensión, movimiento/rotación durante resolución, poses no finitas, límites de plot/build height, separación de coordenadas físicas y de almacenamiento, interacción real con FTB/MineColonies, y ausencia de actuación cuando el binding sigue marcado no ejecutable. Incluir Aeronautics 1.3.2 solo en el perfil de prueba que corresponda. Este informe no afirma que esas pruebas hayan ocurrido.

## Artefacto y entrega estática

El build generó create-military-integration-0.1.0-dev.jar con tamaño 694.341 bytes y SHA-256 6D504468BA51F45CDB5E14483C8DDA725C300912E471D1D500A5749A3AE5FD6C. Es un artefacto local de verificación; no se instaló, publicó ni empaquetó JAR de terceros.

## Validación final

Java 21.0.11. verifyDependencies --offline, clean build --offline, check --offline, git diff --check, Verify-MixinTargets.ps1, Verify-SableBytecode.ps1 y ambos verificadores de Project: Explosive pasaron. Verify-SableMountedSystems.ps1 permanece fallido por las expectativas obsoletas descritas arriba; no se modificó. No se modificó Minecraft ni se hizo QA runtime.

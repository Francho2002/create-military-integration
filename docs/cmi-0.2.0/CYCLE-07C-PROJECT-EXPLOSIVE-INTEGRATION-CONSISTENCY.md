# CMI 0.2.0 — Ciclo 07.C: consistencia de integración de Project: Explosive

## Dictamen

**GO para cerrar el desarrollo del Ciclo 07 en el alcance estático aprobado.** La conversión localizada de bloques a escombros ya no puede continuar si CMI deniega la retirada de su bloque fuente o si `setBlock` devuelve `false`. La autorización se consulta una sola vez en el callsite de la modificación y no se amplió el presupuesto.

Este dictamen no afirma protección universal de Project: Explosive ni aplicación efectiva de mixins en Minecraft. La QA runtime sigue pendiente del Ciclo 10. Se documentan abajo las rutas diferidas y los límites de colocación posterior de escombros.

Baseline: `a0b6d2f3cae3b71c4501dc58f9c7917597226a0d` — rama `develop/cmi-0.2.0`.

## Corrección de conversión a escombros

En 07.B.1, el helper compartido de PE preautorizaba la posición y luego el wrapper de `ServerLevel.setBlock` hacía otra consulta. Ambas consumían el mismo presupuesto de mutaciones. El bytecode PE descarta el booleano de `setBlock` y después invoca `FallingBlockEntity.fall`, de modo que una denegación interna podía dejar continuar los efectos de escombros.

La ruta quedó localizada en `ProjectExplosiveSharedEffectsMixin` y `WariumWorldMutationProtection`:

1. El wrapper de `l0o001o0ol0ilooioooil11i(ServerLevel, double, double, double, float)` abre un scope de operación y un contexto transitorio con la identidad del mundo y la posición física fuente. No autoriza ni modifica el mundo por sí mismo.
2. El wrapper específico del `setBlock` exige ese contexto exacto y ejecuta una única autorización vigente mediante `allowWorldMutation`. Solo si está autorizada invoca el `setBlock` original. Registra el booleano efectivamente devuelto, incluido un rechazo de otro handler.
3. El wrapper específico de `FallingBlockEntity.fall(Level, BlockPos, BlockState)` consume una sola vez el resultado de esa misma operación. Si no hubo retirada autorizada y exitosa, devuelve `null` sin llamar a `fall`; el helper nativo PE ya comprueba ese resultado antes de continuar con el impulso y devolver la entidad.
4. Contextos ausentes, de otro mundo, de otra posición o ya consumidos fallan cerrados. Los contextos se eliminan en `finally`, incluso ante excepciones. No guardan autor, permiso, política diplomática ni identidad del propietario.

La consulta real ocurre en el instante del `setBlock`; no se conserva una autorización de preflight para reutilizarla. Se mantienen `MAX_MUTATIONS = 12_000`, el límite de 256 chunks territoriales, la comprobación del hilo servidor, las posiciones físicas válidas, los chunks ya cargados y las protecciones de MineColonies/Sable. No se carga ningún chunk ni se restaura un bloque después de la operación. Las llamadas permitidas conservan el retorno y la física nativa. En una operación que luego se deniega, el helper PE puede haber consumido su lectura aleatoria inicial antes de llegar al callsite; no se ejecuta la retirada ni se crea el escombro.

La conversión independiente de `multi_block` conserva su guarda anterior. No se amplió el alcance de ese adaptador ni se cambió el presupuesto.

## Contratos y evidencia estática

En `projectexplosive-0.7.2-beta.jar` (SHA-256 `3CBF5A76D8B6123A489DF54F0165C31DF6C5F6993DD07E9506232FCB3F3CEBB2`), `javap -p -c` confirmó para el método compartido:

- `ServerLevel.setBlock(BlockPos, BlockState, int): boolean` en el offset 89, seguido de `pop` en 92.
- `FallingBlockEntity.fall(Level, BlockPos, BlockState): FallingBlockEntity` en el offset 98.
- La rama nativa comprueba si el resultado de `fall` es nulo antes de los siguientes cálculos de movimiento.

El artefacto compilado de Minecraft/NeoForge 21.1.265 confirma el descriptor de `fall`:

`(Level, BlockPos, BlockState)FallingBlockEntity`

El mixin se dirige al descriptor exacto del helper PE y envuelve únicamente sus llamadas a `setBlock` y `fall`. El selector del método obfuscado sigue siendo opcional mediante `@Pseudo` y cadena; no se añadieron imports de clases PE. El JAR de PE permaneció en `candidate-jars` del fixture aislado.

## Matriz consolidada de cobertura

La matriz consolida la auditoría de [07.A](CYCLE-07A-PROJECT-EXPLOSIVE-COMPATIBILITY.md), las protecciones de [07.B](CYCLE-07B-PROJECT-EXPLOSIVE-NATIVE-EFFECT-PROTECTION.md) y el cierre focalizado de [07.B.1](CYCLE-07B.1-NATIVE-EFFECT-PROTECTION-CLOSURE.md). “Protegida” describe callsites/contratos verificados estáticamente y no prueba tejido runtime.

| Familia / operación | Clasificación de desarrollo | Cobertura acreditada y límite |
|---|---|---|
| `small_bomb` / Mk 82 | Protegida en callsites identificados; runtime pendiente | Mutaciones directas y efectos del helper compartido pasan por guards localizados; el filtro de explosiones procesa solo IDs reconocidos y preserva filtros previos. Intercepción experimental sigue desactivada por defecto y separada de protección de efectos. La secuencia de detonación nativa y el orden real de eventos requieren QA. |
| `big_bomb` / Mk 84 | Protegida en callsites identificados; runtime pendiente | Cobertura equivalente a Mk 82 para las operaciones auditadas. No se infiere autoría cuando el artefacto no la proporciona. |
| `fire_bomb` | Protegida en efectos auditados; entidades secundarias pendientes | Daño e ignición exactos se restringen dentro del contexto PE acotado; las entidades secundarias no heredan identidad ni autorización. Callbacks no identificados no se declaran protegidos. |
| `nuclear_bomb` | Protegida en mutación e impacto de entidad identificados | Escritura directa de bloque y el impacto contra entidad del ID exacto pasan por guards localizados. El evento no modifica otros proyectiles ni impactos a bloques; aplicación y orden requieren QA. |
| `icbm` | Protección localizada de explosión y helper compartido; secundarios pendientes | Se conserva el filtro de explosión nativa para el ID exacto y los guards de efectos compartidos. La ruta de creación inspeccionada no copia al hijo el propietario del ICBM. El hijo conserva su política propia y requiere validación runtime. |
| `icbm_booster` | Protección localizada de explosión; autoría desconocida restrictiva | Solo se clasifica el ID exacto en el filtro existente. No se infiere autor desde el ICBM ni se procesa globalmente una explosión de fuente nula. Orden y efectos secundarios requieren QA. |
| `smoketrail` | Protegida en callsites auditados; callbacks externos pendientes | Mutaciones directas y efectos exactos pasan por wrappers; el helper estático identificado usa un contexto PE acotado sin autoría inferida. No se trata como entidad meramente visual ni se reclama cobertura de cualquier consumidor externo. |
| `fire_trail` | Impacto de entidad exacto protegido; resto no universal | El evento nativo restringe el impacto contra entidades para este ID. Conserva colisión a bloques y comportamiento de proyectiles ajenos; tejido runtime y efectos heredados restantes requieren QA. |
| `multi_block` | Daño auditado y conversión previa protegidos; aterrizaje posterior pendiente | El daño de entidad se restringe en el contexto auditado; la selección/conversión de escombros mantiene el guard localizado previo a `fall`. No se propaga permiso a la entidad creada ni se revalida su aterrizaje posterior en otra posición. |
| Helper compartido de conversión PE a `FallingBlockEntity` | Protegido en retirada fuente y creación | Este ciclo liga autorización vigente, retorno real de `setBlock` y llamada a `fall` a la misma posición/mundo/operación. Un rechazo de CMI o de otro handler impide la creación de escombros. La entidad resultante puede desplazarse y aterrizar posteriormente: esa modificación heredada de vanilla no está cubierta por este contexto de un solo callsite. |
| IDs PE desconocidos, autoría ausente/contradictoria o explosión nativa de fuente nula | Bloqueado conservadoramente para autoridad CMI | No se conceden excepciones, adquisición ni neutralización por nombre, coordenada, proximidad o relación con una entidad padre. El filtro PE no clasifica explosiones de fuente nula como PE; las protecciones independientes siguen vigentes. |
| Operaciones PE no localizadas, callbacks externos y modificación posterior no enumerada | Pendiente de integración/QA | Los wrappers exactos no son un hook global. No se asume cobertura de clases/callsites no verificados o de trabajo diferido fuera del scope. |
| Operaciones ambientales, industriales o ajenas a las familias/callsites PE aprobados | Ajena a esta protección militar por decisión | Conservan su comportamiento original y protecciones propias. No se amplían guards globales sobre `Level`, `Entity.hurt`, efectos, `FallingBlockEntity` ni explosiones de Minecraft. |

### Límite concreto de QA para entidades de escombros

El guard temporal cubre la retirada de la posición fuente y la creación inmediata. No adjunta procedencia o permiso a `FallingBlockEntity`; por ello, no afirma protección de su aterrizaje, colocación posterior, callbacks heredados o movimiento a otra dimensión/posición. QA deberá observar, con PE presente, una conversión permitida seguida de aterrizaje en territorio reclamado/aliado y cambios de propietario o territorio entre creación e impacto. No se instaló un hook global ni se alteró el movimiento nativo para anticipar esa integración.

## Consistencia de contextos y permisos

- Los contextos PE y Warium permanecen separados. El contexto nuevo transporta solo un resultado de mutación de un solo uso, no autoría/procedencia ni permiso. Los scopes territoriales actuales continúan siendo la única fuente de decisión.
- La identidad confirmada, la procedencia del efecto y el resultado de protección siguen siendo conceptos separados. `TargetShip`, `LauncherShip`, coordenadas y propietario actual de plataformas no crean autoría.
- Los budgets siguen ligados a la operación/hilo actual; no se introducen autorizaciones persistentes, cachés de permisos ni tareas. La excepción no salta las verificaciones de territorio, Sable, chunk cargado o MineColonies.
- No cambia `NativeExplosionProtection`, `ProjectExplosiveImpactProtection`, `NeutralizationPolicy`, `ProjectExplosivePermitPolicy`, adquisición de objetivos, whitelist de neutralización ni controles experimentales. Protecciones de explosión, entidad, autorización de combate y neutralización permanecen separadas.
- No se restaura ningún bloque/efecto eliminado por otros sistemas. Una respuesta restrictiva no descarta ni neutraliza proyectiles.
- PE continúa opcional; las 13 dependencias de producción y sus hashes permanecen sin cambios. No se empaquetan clases PE ni JAR de terceros.

## Regresiones

Se mantienen las **33 suites** configuradas. `ProjectExplosiveEffectProtectionRegression` pasa **128 aserciones deterministas** y ahora ejerce el flujo de producción de scope → autorización única → retorno real de `setBlock` → guard one-shot de `fall`.

La regresión cubre presupuesto fresco/último/agota, autorización denegada, rechazo nativo externo con `setBlock=false`, ausencia de efectos posteriores, resultado permitido, identidad exacta de mundo/posición, falta de contexto, consumo único, anidación PE, scope Warium activo, ausencia de autoría heredada y limpieza en excepciones. Estas pruebas usan callbacks deterministas en los puntos de producción; no son Minecraft, mixin-weaving ni simulaciones físicas.

## Validación

Todas las comprobaciones se ejecutaron sobre la rama y dependencias del fixture aislado. Java: Microsoft OpenJDK `21.0.11`.

| Comprobación | Resultado | Alcance |
|---|---|---|
| `verifyDependencies --offline` | PASS | Dependencias fijadas de producción; PE continúa fuera de las 13 obligatorias. |
| `clean build --offline` | PASS | Compila, empaqueta y ejecuta las 33 suites. |
| `check --offline` | PASS | 33 suites; regresión PE: 128 aserciones. |
| `git diff --check` | PASS sobre el diff final, incluido este informe | Whitespace del cambio. |
| `Verify-MixinTargets.ps1` | PASS, 286 destinos/métodos declarados | Solo nombres/targets estructurales; no certifica descriptor completo ni tejido runtime. |
| `Verify-ProjectExplosiveCompatibility.ps1` | PASS, 55/55 | JAR opcional y restricciones de compatibilidad. |
| `Verify-ProjectExplosiveInterception.ps1` | PASS, 66/66 | Dependencias exactas y política de intercepción independiente; estático. |
| `javap` PE y Minecraft/NeoForge | PASS | Callsite y descriptores exactos de `setBlock`/`fall` inspeccionados contra el fixture/JAR compilado. |
| Minecraft iniciado / mixins aplicados en juego | PENDIENTE | No se inició Minecraft; QA runtime queda pendiente del Ciclo 10. |

## Artefacto

- JAR: `build/libs/create-military-integration-0.1.0-dev.jar`
- Tamaño: **606,965 bytes**
- SHA-256: `5458F7706E897F7C1E6DCEC38995854B14A6793DA1C06343508509040648A04A`

## Archivos modificados

- `src/main/java/local/cmi/diplomacy/WariumWorldMutationProtection.java`
- `src/main/java/local/cmi/mixin/safety/ProjectExplosiveSharedEffectsMixin.java`
- `src/test/java/local/cmi/diplomacy/ProjectExplosiveEffectProtectionRegression.java`
- `docs/cmi-0.2.0/CYCLE-07C-PROJECT-EXPLOSIVE-INTEGRATION-CONSISTENCY.md`

El `logs/` preexistente se preserva y no se incluye. No se modificaron los JAR originales, dependencias, configuración de combate, datos de mundos o listas de neutralización. No se inició Minecraft ni el Ciclo 08.

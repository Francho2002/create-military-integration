# CMI 0.2.0 — Ciclo 07.B.1: cierre de protección de efectos nativos

## Dictamen

**GO de desarrollo únicamente para las correcciones focalizadas de 07.B.1.** Los cuatro bloqueantes auditados tienen guardas localizadas en producción y las regresiones estáticas requeridas pasan. Esto no declara cubierta toda ruta posible de Project: Explosive ni certifica el tejido real de mixins o el comportamiento jugable; la validación runtime sigue pendiente de QA. No se inició 07.C.

Baseline: `3664fcdc800c05538aa54c6a6baad8506c01ef64`, rama `develop/cmi-0.2.0`.

## Cambios

- `ProjectExplosiveEffectScopeMixin` invoca `original.call()` para `tick()V`. La dependencia compilada es MixinExtras NeoForge 0.5.5; su `Operation.call(Object...)` admite cero argumentos. El bytecode del handler compilado construye un array de argumentos vacío, sin pasar `this`.
- `WariumWorldMutationProtection` incorpora un contexto acotado y marcado exclusivamente para los efectos de Project: Explosive. Los wrappers PE y sus scopes usan `allowProjectExplosiveEntityEffect()`, que rechaza una ruta PE de servidor sin contexto PE. La ruta compartida `allowEntityEffect()` conserva su fallback original para consumidores Warium no contextualizados. Los scopes PE anidados se limpian en `finally` y conservan el presupuesto existente.
- La rutina estática PE de efectos de Smoke Trail recibe su propio scope PE sin autoría inferida. La falta de contexto o de autoría no crea permiso territorial.
- `ProjectExplosiveSharedEffectsMixin` comprueba la posición física antes de ejecutar la conversión del helper que elimina el bloque y llama a `FallingBlockEntity.fall()`. Si la política deniega la posición, el helper devuelve el centinela `null` antes de cualquier cambio o creación de escombros; los consumidores originales comprueban ese resultado. Si permite la operación, se conservan el resultado y la física originales.
- `ProjectExplosiveMultiBlockEffectMixin` preevalúa, sin cargar chunks, la primera posición candidata que el método nativo usaría. Si la conversión está denegada, devuelve `false` antes de llamar a `FallingBlockEntity.fall()` o alterar el estado. Se preserva el orden nativo y el resultado para operaciones permitidas. No se inserta `null` en la ruta cuyo bytecode dereferencia la entidad sin una comprobación.
- `ProjectExplosiveImpactProtection` escucha `ProjectileImpactEvent` en prioridad `LOWEST`, solo en servidor y solo para impactos contra entidades de `projectexplosive:fire_trail` y `projectexplosive:nuclear_bomb`. Revalida al proyectil y al objetivo en la dimensión actual mediante la política existente. Un efecto no autorizado cancela ese impacto antes del callback de `AbstractArrow`; no descarta ni neutraliza el proyectil. Los impactos contra bloques y otros tipos conservan su ruta anterior.
- Se registra el listener común sin referencias a clases PE, por lo que Project: Explosive continúa opcional. No se añadieron dependencias, hashes, excepciones de guerra, capacidades de adquisición ni tipos neutralizables.

## Matriz de las brechas corregidas

| Ruta | Estado en 07.B.1 | Límite |
|---|---|---|
| Scope `tick()V` de los ocho tipos PE auditados | Corregido: handler sin argumentos, con contexto PE explícito y presupuesto acotado | La aplicación del mixin requiere QA runtime |
| Helper compartido de conversión a `FallingBlockEntity` | Bloqueado antes del primer `setBlock` si la posición no está autorizada; retorno `null` aceptado por sus consumidores | Descriptor y consumidor verificados estáticamente; comportamiento jugable pendiente |
| Conversión de debris de `multi_block` | Bloqueada antes de `fall()` cuando no hay autorización; retorna `false` y no produce efectos secundarios | Preflight usa únicamente posición física, límites, chunks ya cargados y estado de aire |
| Impacto de entidad de `fire_trail` | Restringido mediante el evento nativo de impacto para su ID exacto | Solo impactos contra entidades; evento cancelado deja el proyectil en vuelo según el contrato de NeoForge |
| Impacto de entidad de `nuclear_bomb` | Restringido mediante el mismo evento y revalidación contextual | La protección previa de mutaciones directas de bloques se conserva por separado |
| Static helper de efectos de Smoke Trail | Ejecutado dentro de contexto PE acotado y sin autoría inferida | No cubre callbacks o rutas PE diferentes de los métodos auditados |
| Efectos PE fuera de contexto | Denegados por la puerta PE; la semántica compartida Warium no cambia | Las rutas no identificadas en el JAR no se declaran protegidas por inferencia |

La política territorial, MineColonies, PvP, Sable, presupuestos y la política de identidad desconocida/contradictoria siguen siendo las existentes. No se modifican filtros previos ni se restauran efectos retirados por otros sistemas.

## Contratos y descriptores verificados

- Los ocho destinos PE del scope declaran `tick()V`.
- El helper estático de Smoke Trail usa `(ServerLevel, Iterable, Vec3)V`.
- La rutina `multi_block` usa `(BlockPos, BlockState)Z`.
- El helper de escombros compartido usa `(ServerLevel, double, double, double, float)FallingBlockEntity`.
- `FallingBlockEntity.fall(Level, BlockPos, BlockState)` coincide con el artefacto compilado de Minecraft/NeoForge 21.1.265.
- `ProjectileImpactEvent` expone el proyectil y el resultado de impacto. En el bytecode fijado, `AbstractArrow` consulta el hook de impacto antes de despachar `hitTargetOrDeflectSelf`.
- Los wrappers nuevos conservan el número y tipo de argumentos, receptor y retorno de cada método. La coerción existente del parámetro ofuscado del helper compartido se conserva.
- `Verify-MixinTargets.ps1` comprueba destinos y nombres de método; no certifica el descriptor completo ni el tejido runtime.

## Regresiones y validación

`check --offline` pasa las **33 suites** existentes. `ProjectExplosiveEffectProtectionRegression` pasa **101 aserciones deterministas**. La extensión cubre los dos IDs exactos, exclusión de otros proyectiles, separación entre impactos a entidad y bloque, contexto PE ausente, aislamiento frente a scopes Warium, limpieza tras anidación/excepción, preflight de posiciones de debris y rechazo antes de ejecutar una mutación. Son pruebas de contratos de producción, no simulaciones de Minecraft.

| Validación | Resultado | Alcance |
|---|---|---|
| Java 21, `verifyDependencies --offline` | PASS | Los 13 hashes de producción fijados |
| `clean build --offline` | PASS | Compilación, empaquetado y suites existentes |
| `check --offline` | PASS | 33 suites; PE: 101 aserciones |
| `Verify-MixinTargets.ps1` | PASS | 286 destinos/nombres de métodos; estructural solamente |
| `Verify-ProjectExplosiveCompatibility.ps1` | PASS, 55/55 | JAR opcional y restricciones existentes |
| `Verify-ProjectExplosiveInterception.ps1` | PASS, 66/66 | Dependencias exactas y política independiente de intercepción; estático |
| `FallingBlockEntity.fall`, evento y selectores nuevos | PASS | Descriptores inspeccionados con `javap` contra JAR fijados |
| Contrato MixinExtras y bytecode `original.call()` | PASS | MixinExtras 0.5.5; invocación compilada con cero argumentos |
| `git diff --check` | PASS | Repetido después de crear este informe |
| Minecraft/runtime y aplicación visual de mixins | PENDIENTE | No se inició Minecraft; QA conserva esta validación |

El verificador de mixins informa que no valida tejido runtime. Ninguna comprobación con `javap`, proxy o fixture se presenta como conexión jugable.

## Artefacto

- JAR: `build/libs/create-military-integration-0.1.0-dev.jar`
- Tamaño: **604,415 bytes**
- SHA-256: `D7413D212D8ACAA6A3449BB1B3BF241AF22B745617A8776EEE9D4F5439C242FA`

## Archivos modificados

- `src/main/java/local/cmi/CreateMilitaryIntegration.java`
- `src/main/java/local/cmi/diplomacy/WariumWorldMutationProtection.java`
- `src/main/java/local/cmi/diplomacy/ProjectExplosiveImpactProtection.java` (nuevo)
- `src/main/java/local/cmi/mixin/safety/ProjectExplosiveEffectScopeMixin.java`
- `src/main/java/local/cmi/mixin/safety/ProjectExplosiveSharedEffectsMixin.java`
- `src/main/java/local/cmi/mixin/safety/ProjectExplosiveMultiBlockEffectMixin.java`
- `src/main/java/local/cmi/mixin/safety/ProjectExplosiveSmokeEntityEffectMixin.java`
- `src/main/java/local/cmi/mixin/safety/ProjectExplosiveSmallBombEffectMixin.java`
- `src/main/java/local/cmi/mixin/safety/ProjectExplosiveBigBombEffectMixin.java`
- `src/main/java/local/cmi/mixin/safety/ProjectExplosiveFireBombEffectMixin.java`
- `src/test/java/local/cmi/diplomacy/ProjectExplosiveEffectProtectionRegression.java`
- `docs/cmi-0.2.0/CYCLE-07B.1-NATIVE-EFFECT-PROTECTION-CLOSURE.md`

El directorio local preexistente `logs/` se preserva y no forma parte del ciclo. No se iniciaron Minecraft ni el siguiente ciclo.

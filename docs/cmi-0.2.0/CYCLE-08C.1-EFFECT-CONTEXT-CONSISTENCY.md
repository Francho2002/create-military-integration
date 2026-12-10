# CMI 0.2.0 — Cycle 08.C.1: Effect Context Consistency

**Rama:** `develop/cmi-0.2.0`

**Baseline auditada:** `9ad7e55401060af51ca45ac839803ecbe74b8130`
**Dictamen:** **GO** para cerrar Air War dentro de las rutas estáticas corregidas. No certifica comportamiento jugable; QA runtime permanece asignado al Ciclo 10.

## Alcance

Esta corrección focaliza los contextos de efectos de `ExplosionUtils` y el callback diferido de `applyDelayedProjectileShockwave`. Reutiliza `ExplosionCall` y su comparación de fuente, centro y radio ya empleados por `WariumWorldMutationProtection` para las explosiones Warium. No repite el inventario general del mod ni modifica las políticas territoriales, diplomáticas o de neutralización.

Air War continúa como integración opcional. Se conservaron las 13 dependencias obligatorias y sus hashes. No se modificó ni empaquetó ningún JAR original.

## Contextos separados

| Contexto | Uso y límite |
|---|---|
| Mutaciones del mundo (`SCOPES`) | Reutiliza el presupuesto territorial/mutacional existente entre operaciones anidadas del mismo nivel. Cada escritura continúa revalidándose en su callsite. |
| Protección de entidades (`EffectContext`) | Conserva autoría y candidatos de origen de la operación. Las operaciones Air War anidadas en el mismo nivel comparten el presupuesto de 256 comprobaciones; las rutas Warium y Project: Explosive no heredan ese presupuesto ni cambian su semántica. |
| Identificación de explosión (`AirWarExplosionContext`) | Se abre solo alrededor del `Level.explode` exacto de `safeExplode`, o alrededor de la instancia exacta de `Explosion.explode` de `explodeProjectileImpact`. Una operación de daño o mutación por sí sola no marca una explosión. |

Los marcadores se almacenan en pilas temporales por hilo y se retiran en `finally`. La identificación de una explosión no contiene autoría ni concede permisos.

### Callsite de `safeExplode`

El JAR Air War 5.00 contiene una llamada a `Level.explode` dentro de `ExplosionUtils.safeExplode(Level, double, double, double, float, boolean)`. Su fuente nativa es `null`. El `WrapOperation` ahora abre el marcador únicamente durante esa invocación. `NativeExplosionProtection.isCurrentAirWarExplosion` exige el mismo objeto de nivel y reutiliza `ExplosionCall.matches`, que compara además fuente, centro y radio exactos. Una explosión ajena con fuente nula y parámetros distintos no coincide.

### Callsite de impacto

`ExplosionUtils.explodeProjectileImpact(LevelAccessor, double, double, double, Entity, ProjectileExplosionProfile)` construye su explosión directamente y llama una vez a `Explosion.explode()`. El wrapper limita el marcador a esa llamada y comprueba la identidad del objeto `Explosion`, en vez de inferirla desde una entidad fuente compartida.

### Daño y callback diferido

`runAirWarEffectOperation` ya no marca una explosión: crea exclusivamente el contexto de efecto y el ámbito de mutaciones asociado a la operación. `allowAirWarEntityEffect` reutiliza el contexto Air War actual solo cuando coinciden nivel y entidad fuente; si no hay contexto apropiado, evalúa el objetivo en una operación Air War acotada. Así, una comprobación individual no abre un contexto de explosión ni usa la semántica permisiva sin ámbito que se conserva para consumidores Warium.

El ámbito del shockwave diferido cubre ahora el método `applyDelayedProjectileShockwave` completo, incluida su selección original de objetivos y sus callbacks. Los callbacks comparten el límite existente de 256 comprobaciones en lugar de abrir un presupuesto por objetivo. La autoría se vuelve a resolver con el propietario y el proyectil explícitos; una ausencia o contradicción sigue sin conceder autoridad.

El callback conserva la invocación original de Air War. CMI revalida el objetivo y la autorización antes de entrar; un contexto efímero registra el retorno de su `hurt`. Guards localizados en los callsites siguientes de `setDeltaMovement`, la escritura de `hurtMarked` y el envío del paquete solo ejecutan la operación original cuando `hurt` retorna `true`. Si CMI u otra protección rechaza el daño, no continúa el impulso ni su sincronización. Si el daño se acepta, Air War conserva su cálculo de movimiento y secuencia nativa. No se altera el radio, daño, guiado, potencia ni adquisición.

El fallback de daño de `safeExplode` utiliza la puerta específica `allowAirWarEntityEffect`. Esto evita que una ruta Air War sin contexto herede la autorización permisiva de `allowEntityEffect`; el comportamiento de consumidores Warium no contextualizados permanece intacto.

## Descriptores y puntos contrastados

El SHA-256 de `create_the_air_wars-5.00.jar` se recalculó: `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C`.

Se contrastaron con `javap` del JAR fijado los siguientes contratos:

| Método / instrucción | Descriptor contrastado | Integración |
|---|---|---|
| `ExplosionUtils.safeExplode` | `(Lnet/minecraft/world/level/Level;DDDFZ)V` | Envuelve su única invocación a `Level.explode(Entity,DamageSource,ExplosionDamageCalculator,DDD,F,Z,ExplosionInteraction,ParticleOptions,ParticleOptions,Holder):Explosion`. |
| `ExplosionUtils.explodeProjectileImpact` | `(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;Lhi/util/ExplosionUtils$ProjectileExplosionProfile;)V` | Envuelve su única invocación a `Explosion.explode()V` por identidad de instancia. |
| `ExplosionUtils.applyDelayedProjectileShockwave` | `(Lnet/minecraft/world/level/Level;DDDFLnet/minecraft/world/entity/Entity;)V` | Abre un ámbito Air War acotado para el flujo completo de consulta y callbacks. |
| `lambda$applyDelayedProjectileShockwave$2` | `(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/phys/Vec3;)V` | Conserva la comprobación de identidad/territorio y hace dependiente el impulso del resultado real de `hurt`. |
| `lambda$damageNearbyEntities$0` | `(Lnet/minecraft/world/phys/Vec3;FLnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)V` | El `hurt` de fallback usa la autorización Air War específica con fuente nula. |
| `LivingEntity.setDeltaMovement` dentro del callback diferido | `(Lnet/minecraft/world/phys/Vec3;)V` | `WrapOperation` conserva la llamada original solo cuando el `hurt` exacto fue aplicado. |
| `LivingEntity.hurtMarked` dentro del callback diferido | Campo `Z`, escritura `PUTFIELD` | `Redirect` conserva la escritura original solo cuando el `hurt` exacto fue aplicado. |
| `ServerGamePacketListenerImpl.send` dentro del callback diferido | `(Lnet/minecraft/network/protocol/Packet;)V` | `WrapOperation` conserva el paquete original solo cuando el `hurt` exacto fue aplicado. |

El contrato `ExplosionCall` compartido coincide por nivel, fuente, centro y radio. En la ruta que construye directamente una instancia, la identidad del objeto ofrece la comprobación más precisa. Los descriptores no fueron validados por el verificador de clases destino únicamente: también se cotejaron contra el JAR Air War y el artefacto generado de NeoForge 21.1.265.

La comprobación focalizada con `javap -p -s -c` confirmó una invocación a `Level.explode` en `safeExplode`, una a `Explosion.explode` en `explodeProjectileImpact`, y exactamente una invocación a cada callsite del callback diferido: `LivingEntity.hurt`, `setDeltaMovement`, escritura de `hurtMarked` y `ServerGamePacketListenerImpl.send`. Se revisó el contrato de los wrappers: `WrapOperation` recibe receptor y argumentos de la llamada antes de `Operation<T>`; `WrapMethod` recibe argumentos del método antes de `Operation<T>`. El perfil opcional conserva `@Coerce Object`; los handlers nuevos usan tipos de NeoForge exactos.

## Regresiones

Se amplió `AirWarEffectProtectionRegression` para ejercer los cuerpos de contexto y las puertas usadas en producción. Comprueba coincidencia exacta de llamadas con fuente nula, rechazo de otra ubicación/radio y nivel, anidación y restauración del marcador, identidad exacta de instancia, separación entre contexto de entidades y explosiones, ausencia de contexto, presupuesto compartido y agotamiento, limpieza ante excepciones, conservación de la semántica Warium/Project: Explosive y omisión de efectos secundarios cuando el daño no se aplica.

La suite pasa **364 aserciones deterministas**. `clean build` y `check` conservan las 35 suites. También se ejecutaron las regresiones de Air War (47 aserciones), Warium y Project: Explosive. Estas pruebas ejercen funciones de producción, pero no son pruebas de aplicación de mixins dentro del juego.

## Validación

| Verificación | Resultado |
|---|---|
| `verifyDependencies --offline` | PASS; 13 dependencias obligatorias verificadas. |
| `clean build --offline` | PASS con Java 21; compilación y las 35 suites terminaron correctamente. |
| `check --offline` | PASS; 35 suites, incluida AirWarEffectProtectionRegression. |
| `git diff --check` | PASS sobre los cambios finales. |
| `Verify-MixinTargets.ps1` | PASS: 298 clases destino y nombres de métodos de inyección presentes. Es estático y no certifica descriptores completos ni weaving runtime. |
| `Verify-ProjectExplosiveCompatibility.ps1` | PASS; 55 comprobaciones. |
| `Verify-ProjectExplosiveInterception.ps1` | PASS; 66 comprobaciones estáticas con los hashes fijados. |

No se inició Minecraft. La carga real de mixins, el orden entre listeners de otros mods, los efectos de explosiones dentro del juego y el comportamiento visual del callback permanecen como QA runtime del Ciclo 10. No se afirma mejora de TPS.

## Artefacto y entrega

JAR CMI: `build/libs/create-military-integration-0.1.0-dev.jar`, **694.341 bytes**, SHA-256 `6D504468BA51F45CDB5E14483C8DDA725C300912E471D1D500A5749A3AE5FD6C`.

**Dictamen de desarrollo: GO** dentro de las rutas y contratos corregidos aquí. No se amplió la integración Air War a otros efectos ni se inició el Ciclo 09.

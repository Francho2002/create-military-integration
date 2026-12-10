# Ciclo 08.C — Protección de efectos nativos de Air War

**Rama:** `develop/cmi-0.2.0`

**Baseline aprobada:** `fa1d91045a88bd693c35182ee2be0847ca95094a`

**Dictamen:** GO para cerrar el desarrollo del Ciclo 08 dentro de las rutas auditadas. La cobertura no es universal y no sustituye QA runtime del Ciclo 10.

## Alcance y artefactos

Se inspeccionó el fixture opcional `create_the_air_wars-5.00.jar`: 21.313.903 bytes, SHA-256 `09F87736350CC23EB578B9868D7767268EF748B1EDE8A995C51EE788282E6C1C`. El hash coincide con el artefacto autorizado. Air War no se agregó a las dependencias obligatorias, a `dependency-hashes.properties` ni al JAR de CMI.

Las integraciones nuevas usan destinos `@Pseudo` con nombres de clase, sin referencias Java obligatorias a Air War. Si el mod está ausente, esos destinos opcionales no se resuelven; el listener de daño también filtra por IDs registrados exactos. Esta comprobación es estática, no una prueba de arranque con Air War ausente.

## Cambios efectivos

- `NativeExplosionProtection` aplica su política existente a las explosiones de `ExplosionUtils` durante el ámbito síncrono de las llamadas auditadas, incluso cuando `safeExplode` crea una explosión con fuente nula. Se incorporó únicamente `create_the_air_wars:fpv_drone` como fuente exacta: su clase extiende `Entity`, no `Projectile`, y su campo UUID no se convierte en autoría. Sin autor acreditado se conservan las restricciones territoriales/PvP existentes; no se infiere dueño.
- `AirWarEffectProtection` atiende `LivingIncomingDamageEvent` solo para 15 IDs de munición Air War auditados. Revalida identidad, objetivo y protecciones mediante `WariumWorldMutationProtection.allowEntityEffect`; cancela únicamente el daño que esa política deniega. No descarta entidades ni las añade a adquisición o neutralización.
- `WariumWorldMutationProtection` crea ámbitos temporales acotados para explosiones y efectos de Air War. Los ámbitos anidados comparten el presupuesto de la operación en el mismo nivel, mantienen separada la autoría y se limpian en `finally`. Los callbacks diferidos abren un ámbito nuevo en el momento de ejecución y no conservan permisos anteriores.
- Mixins opcionales protegen los callsites directos enumerados abajo. Los guards pasan la operación original en cliente cuando corresponde; la decisión CMI se aplica en servidor. No se agregaron tareas, tickets, escaneos globales ni carga forzada de chunks.
- Se mantiene bloqueada la llamada de Air War que impulsa construcciones de subniveles Sable. CMI no habilita actuación Sable antes del Ciclo 09.

No se cambiaron física, guiado, potencia, diplomacia, listas de neutralización ni las integraciones administrativas 08.B/08.B.1/08.B.2.

## Matriz consolidada de rutas

| Ruta / evidencia en el JAR fijado | Tratamiento en CMI | Estado |
|---|---|---|
| `ExplosionUtils.safeExplode(Level,DDD,F,Z)`; `Level.explode` usa fuente nula | El wrapper identifica solo la ejecución de este método. `ExplosionEvent.Detonate` pasa por `NativeExplosionProtection`; autoría desconocida no concede excepción. | Protegida estáticamente en territorio reclamado, indeterminado y protecciones independientes. En terreno no protegido se conserva la política nativa. |
| `ExplosionUtils.explodeProjectileImpact(LevelAccessor,DDD,Entity,ProjectileExplosionProfile)`; construye `Explosion`, llama `EventHooks.onExplosionStart`, `Explosion.explode()` y finaliza | `Explosion.explode()` del artefacto NeoForge 21.1.265 emite `ExplosionEvent.Detonate`. El contexto Air War es exacto a nivel/fuente y síncrono; el handler común filtra bloques y entidades. | Protegida estáticamente; autor nativo/histórico solo cuando se acredita por las rutas vigentes. |
| `FpvDroneEntity.explode()`; `ServerLevel.explode` | El ID exacto se reconoce en `NativeExplosionProtection`. Su UUID interno no se interpreta como identidad de jugador. | Protección conservadora ante identidad ausente. |
| `createCustomSphericalCrater`: 5 `Level.setBlock`; `applyShockwaveEffects`: 1 `Level.destroyBlock` y 1 `Level.setBlock`; `scorchGround`: 1 `Level.setBlock` | Cada operación consulta `allowWorldMutation` inmediatamente antes de mutar. Cliente conserva el flujo original. | Protegida por posición; sin permiso de daño estructural derivado de combate. |
| `OrdnanceImpactTerrain.scar(Entity,BlockPos)`: 3 `ServerLevel.setBlock` | `scar` abre un ámbito acotado y cada escritura vuelve a validar la posición. El paquete cosmético previo puede mostrarse aunque una escritura esté denegada; no cambia el mundo ni concede permiso. | Protegida estáticamente; sin restauración posterior de bloques. |
| `WindowShockwave.lambda$schedule$0`: 1 `ServerLevel.destroyBlock` | El callback diferido crea un ámbito nuevo y vuelve a comprobar territorio y chunk cargado cuando se ejecuta. El original ya usa `hasChunkAt` y no carga el chunk. | Protegida en el instante efectivo. |
| `MachinegunShellEntity.onHitBlock(BlockHitResult)`: 1 `Level.destroyBlock` | Se protege esa llamada en servidor. La colisión original, las partículas y la eliminación del proyectil continúan; el rechazo solo conserva el bloque. | Protegida estáticamente para esa mutación. |
| `lambda$damageNearbyEntities$0`: 1 `LivingEntity.hurt`, llamada desde el fallback de `safeExplode`; `lambda$applyDelayedProjectileShockwave$2`: 1 `LivingEntity.hurt` más impulso | El fallback usa el contexto sin autor de `safeExplode`. El callback diferido resuelve de nuevo owner/proyectil; si faltan o se contradicen, el efecto se decide con política de identidad desconocida. Al denegar, el wrapper omite el daño y el impulso juntos. | Protegida estáticamente en esos callsites. |
| `LivingEntity.hurt` heredado por las 15 entidades de munición identificadas | Evento cancelable NeoForge limitado a IDs exactos: `machinegun_shell`, `sc_250`, `rim_7`, `aim9x`, `nine_k_119m`, `c_25a`, `m_24`, `tomahawk`, `cannon_shell`, `fab_3000`, `vihr`, `fab_1500`, `kh101`, `x25ml`, `c75`. | Revalidación antes del daño. No cubre IDs futuros o desconocidos; estos no ganan permisos. |
| `ProjectileShockwave.pushConstructions(ServerLevel,Vec3,float)` enumera subniveles Sable | La llamada se mantiene bloqueada; no se propaga autoría ni se usa una posición de plot como posición física. | Bloqueada conservadoramente hasta la integración Sable autorizada. |
| `SonarPriShchielchkiePKMPoBlokuProcedure` aplica efecto `LOCATION`; `DamagedOrdnance.hurt` resuelve interacción de artillería nativa; partículas, selección, controladores, estado de munición, limpieza y registros/tickets originales | Sin cambios: no se clasifican como daño militar territorial de estas rutas ni como neutralización CMI. | Ajenas a esta capa por finalidad y contrato observados; mantienen comportamiento nativo. |

La tabla limita el dictamen a las clases, métodos e instrucciones comprobados en el JAR 5.00. No afirma protección universal de todo efecto de Air War ni de futuras versiones.

## Descriptores y puntos de integración comprobados

Los descriptores de los métodos destino se contrastaron con `javap -p -s` del JAR exacto. Entre ellos: `safeExplode(Level,DDD,F,Z)V`, `explodeProjectileImpact(LevelAccessor,DDD,Entity,ProjectileExplosionProfile)V`, `scorchGround(LevelAccessor,DDD,I)V`, `OrdnanceImpactTerrain.scar(Entity,BlockPos)BlockPos`, el callback `WindowShockwave.lambda$schedule$0(ServerLevel,BlockPos,BlockState,Vec3)V` y `MachinegunShellEntity.onHitBlock(BlockHitResult)V`.

Los callsites se contaron con `javap -p -c`: 5 escrituras del cráter; 1 destrucción y 1 escritura del shockwave; 1 escritura de scorch; 3 escrituras en `scar`; 1 destrucción diferida de ventana; 1 destrucción en impacto de la ametralladora; 1 `hurt` en cada callback de daño; y las llamadas directas `Explosion.explode()` / `ServerLevel.explode()` indicadas en la matriz. El bytecode NeoForge muestra que `LivingEntity.hurt` invoca `CommonHooks.onEntityIncomingDamage` y retorna antes del resto del procesamiento si el evento se cancela.

Los handlers `WrapMethod` reciben los argumentos del método objetivo y `Operation<T>` al final; los `WrapOperation` reciben el receptor y argumentos del callsite, seguidos de `Operation<T>`. El parámetro de perfil PE-like de Air War usa `@Coerce Object` para evitar una referencia obligatoria a la clase opcional. La inspección estática no certifica que Mixin aplique en Minecraft.

## Regresiones y validación

`AirWarEffectProtectionRegression` se registró en `check` y ejecutó 76 aserciones sobre los filtros exactos, exclusiones, presupuesto, ámbitos de producción anidados, mutación denegada y limpieza ante excepciones. `check` conserva las 34 suites previas; el build ejecutó también la nueva suite.

| Verificación | Resultado |
|---|---|
| `verifyDependencies --offline` | PASS; las 13 dependencias obligatorias conservaron sus hashes. Air War permaneció opcional en el fixture. |
| `clean build --offline` | PASS con Java 21; compilación, `check` y 35 suites de regresión. |
| `check --offline` | PASS por separado; 35 suites de regresión. |
| `git diff --check` | PASS; se repitió tras crear este informe. |
| `Verify-MixinTargets.ps1` | PASS: 298 clases destino y nombres de métodos declarados presentes. El script no certifica descriptores completos ni weaving runtime. |
| `Verify-ProjectExplosiveCompatibility.ps1` | PASS: 55 comprobaciones. |
| `Verify-ProjectExplosiveInterception.ps1` | PASS: 66 comprobaciones, incluidas las huellas PE, CBC, Radars y NeoForge fijadas. |

**No se inició Minecraft.** Las pruebas y verificadores son deterministas/estáticos; la aplicación real de los mixins, carga con y sin Air War, orden con otros mods de protección, comportamiento de explosiones, daño, frontera entre claims, callback diferido, liberación de tickets y rendimiento quedan para QA del Ciclo 10. No se afirma mejora de TPS.

JAR candidato de CMI: `create-military-integration-0.1.0-dev.jar`, 688.715 bytes, SHA-256 `E759714B08DFB9E67422238CF18BECD5F51C56089781013C25250667809A87A8`.

## Dictamen

**GO para cerrar el Ciclo 08 a nivel de desarrollo** respecto de las rutas Air War identificadas y guardadas en esta matriz. Los caminos de Sable que requieren autoridad no acreditada permanecen bloqueados. El dictamen no certifica runtime ni cobertura de todas las operaciones del mod; esas validaciones permanecen asignadas al Ciclo 10.

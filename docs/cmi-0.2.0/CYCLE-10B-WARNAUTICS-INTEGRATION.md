# CMI 0.2.0 — Integración de Warnautics CE 1.2.1

**Estado:** integración estática de desarrollo. La validación funcional de 10.B queda pospuesta al candidato final por instrucción del Director; este informe no la marca como PASS ni cierra el ciclo.

**Rama:** `codex/10b-warnautics-integration` · **Baseline:** `b8641da6fea39ca1c36764f983b9b83fb751926a`
**Artefacto:** `Create_Warnautics-1.2.1-mc.1.21.1.jar` · **Mod ID / versión:** `cbc_more_content` / `1.2.1`
**SHA-256:** `99534470A8FD5AAA6E5465C73746D44485D3A0D493186EA5C4DAA3366B11DE19`

## Alcance

Se conectó la propiedad terrestre, la autorización contextual, los contratos actuales de Create: Radars, la diplomacia de CMI y las protecciones territoriales existentes a puntos localizados de Warnautics. La dependencia queda opcional, fijada a `[1.2.1]`; CMI no importa clases Java de Warnautics y no empaqueta su JAR. Las trece dependencias obligatorias y sus hashes no cambiaron.

No se cambió la política diplomática, la lista autorizada de neutralización, la física del mod ni la integración de Sable. No se repitieron las pruebas 10.A ya aprobadas ni se inició una validación funcional de 10.B.

## Propiedad y configuración

`NativeConfigurationService` captura el propietario autenticado únicamente durante una colocación confirmada del BlockEntity actual. Se añadieron por ID de registro exacto:

| Componentes terrestres admitidos | Tratamiento |
|---|---|
| `cbc_more_content:aim9`, `c4`, `cruise_missile`, `unguided_rocket`, `rocket_pod`, `hardpoint`, `missile_launchpad`, `sea_mine`, `siren` | Captura autenticada en los datos persistentes del BlockEntity vigente. La identidad no se recupera desde coordenadas o interacción posterior. |
| Entidades auxiliares, IDs desconocidos y bloques sin BlockEntity | Sin identidad militar CMI por esta ruta. |

Los handlers de servidor de Launchpad Settings, Aim-9 Settings, Rocket Pod Settings, Radar Settings, Hardpoint Mode, Configure C4, C4 Code, Siren Settings y Configure Bomb se envuelven en puntos exactos del artefacto. Antes de continuar la escritura original, el adaptador comprueba jugador servidor autenticado, hilo del servidor, dimensión, chunk ya cargado, alcance máximo de 8 bloques, tipo e instancia actual y propietario CMI confirmado. Las ubicaciones de subniveles Sable quedan fuera de esta autorización.

La ruta original de `DropBombBlock` no tiene BlockEntity ni identidad persistente de propietario. Para esos seis tipos de bloque se conserva su flujo nativo de clave de configuración, limitado por dimensión, alcance, carga y exclusión Sable; no se presenta como autorización CMI por propietario. Los componentes desconocidos se rechazan. La escritura/armado del código de C4 requiere propietario; el desarmado sigue usando la comprobación nativa de contraseña.

## Diplomacia y autorización de objetivos

FTB Teams y los servicios de `CombatServices` siguen siendo la autoridad diplomática. Las listas de Warnautics no se convierten en relaciones diplomáticas.

| Ruta | Comprobación añadida |
|---|---|
| Radar Settings | Solo los tipos auditados `create_radar:stationary_radar`, `create_radar:radar_bearing` y `create_radar:network_filterer`, con propiedad CMI vigente. |
| Launchpad en modo Radar | Controlador y radar cargados, red nativa vigente de un solo radar, identidad y propietario actual iguales en lanzador/controlador/radar, y contacto seleccionado actual mediante UUID de entidad cargada. No se usa el fallback nativo por coordenadas para el modo Radar. |
| Objetivo entidad | `CombatServices.canEngage` evalúa la decisión diplomática y territorial vigente. Un dato de contacto del cliente no sirve como prueba de identidad. |
| Objetivo proyectil | Se consulta exclusivamente `CombatServices.canNeutralize`. Los IDs de munición Warnautics se reconocen para atribución/contactos, pero se excluyen explícitamente de neutralización; por ello la ruta actual de Aim-9 contra `cbc_more_content:cruise_missile` permanece bloqueada por la lista existente. |
| Launchpad en modo coordenadas | Posición física dentro de límites, chunk cargado, fuera de Sable y `CombatServices.isProtected` falso. |
| Autoría al disparar | Solo se registra después del setter nativo exacto `CruiseMissileProjectile.setController(BlockPos)`, con controlador y red simple vigentes. No se reconstruye autoría desde coordenadas. |

La restricción de Aim-9 es deliberada: reconocer una munición no habilita su neutralización. Cualquier ampliación de esa lista requiere una decisión de ciclo separada.

## Protección de efectos

Los 12 IDs de munición registrados (`aim9`, `c4`, `cruise_missile`, `unguided_rocket`, `hydra_70`, `grenade`, las seis bombas y `moab`) se incorporan al reconocimiento exacto de fuentes de explosión y contactos. Esto no los añade a la política de neutralización. `tripwire`, `bounding_mine`, `blast_debris` y tipos desconocidos no se promueven a municiones por herencia o nombre parcial.

| Ruta verificada en el JAR | Protección de CMI |
|---|---|
| `ExplosionEvent.Detonate` con fuente Warnautics reconocida | Reutiliza `NativeExplosionProtection`: mantiene el filtro de FTB Chunks, protección independiente de MineColonies y rechazo conservador ante territorio, identidad o chunk indeterminados. |
| `WarnauticsExplosion.explode()` | Marca solo la instancia exacta mientras ejecuta el método. Esto permite filtrar también explosiones acreditadas con fuente nula sin clasificar explosiones ajenas con fuente nula. |
| `WarnauticsExplosion.finalizeExplosion(boolean)` | Antes del finalizador CBC, filtra `getToBlow()` con `WariumWorldMutationProtection.allowWorldMutation`; se retiran las posiciones denegadas, sin restaurar bloques. Una lista que supera el presupuesto de mutaciones queda vacía. |
| `BlastScorch.scuffAt` y `BlastScorch$Change.apply` | La pasada comparte el presupuesto de mutaciones de Warium; el `ServerLevel.setBlock` localizado se autoriza de nuevo en la posición física efectiva. |
| `BombExplosionHandler.detonateInternal` / `applyBlastToEntities` | Cada operación abre un ámbito acotado. El gate en `Entity.ignoreExplosion` preserva la inmunidad nativa y evita toda la rama posterior de daño e impulso cuando CMI deniega el objetivo. Autor conocido requiere `canEngage`; sin autor solo se conserva el efecto sobre entidades no jugadoras en posiciones cargadas y no protegidas. |
| `MineExplosionHandler.detonateSmallShrapnel` | Presupuesto compartido y finito para efectos de entidades. La instancia de explosión entregada a CBC queda identificada exactamente; `hurt`, `ConcussionHandler.offer` y `mayChipBlock` se filtran en sus callsites. |
| `C4BlockEntity.blow` | La retirada del bloque C4 pasa por la autorización territorial y se registra el resultado real de `setBlock`. Si CMI u otro handler deniega la retirada, no se ejecuta `detonateBreachingCharge`. Si se retira correctamente, la autoría se conserva solo en el ámbito síncrono de esa operación y solo cuando el BlockEntity C4 tenía propietario confirmado. |

Las operaciones de `BombExplosionHandler` incluyen los callbacks diferidos del propio mod: cada nueva detonación vuelve a pasar por los wrappers y obtiene presupuesto fresco. No se cambiaron sus tickets, cola ni límites. Las rutas directas protegidas usan coordenadas físicas cargadas; CMI no carga chunks.

La lectura del bytecode distingue una limitación concreta: `detonateInternal` construye `WarnauticsExplosion`, consulta `IndexPlatform.onExplosionStart`, ejecuta `applyBlastToEntities` y después llama a `finalizeExplosion(false)`; ese método no contiene una llamada directa a `WarnauticsExplosion.explode()`. Por ello, el guard de `explode()`/`ExplosionEvent` no se declara cobertura universal de todas las bombas. La protección de `applyBlastToEntities` y del finalizador sí está conectada a los callsites observados. QA debe confirmar qué listas de bloques se completan y qué secundarios siguen cada variante de munición.

La ruta ambiental de `BarbedWireBlock.entityInside` mantiene el daño nativo de contacto. No tiene autoría de arma ni propietario de componente que permita asignarla con seguridad a un combate. No se añadió un hook global de daño.

## Sable y límites conservados

La integración de actuación montada de Sable permanece bloqueada. Las ubicaciones en subniveles Sable se rechazan en configuración/launchpad; las mutaciones territoriales CMI usan `WariumWorldMutationProtection`, que conserva la política vigente de 09.C. Este trabajo no transforma coordenadas de plots ni convierte la propiedad de un subnivel en permiso general.

No se modificaron Sable Cleanup, diplomacia, territorios, daño físico, tablas de adquisición ni listas de neutralización. Los componentes antiguos sin identidad CMI suficiente siguen bloqueados para escrituras administrativas.

## Verificación realizada

| Verificación | Resultado |
|---|---|
| `compileJava --offline` con Java 21 y el fixture aislado aprobado | PASS |
| `warnauticsIntegrationRegression --offline` | PASS, 90 aserciones deterministas |
| `Verify-WarnauticsIntegration.ps1` contra el JAR indicado | PASS; hash, metadatos, descriptores/callsites seleccionados, mixins opcionales y ausencia de imports directos |
| `git diff --check` | PASS |
| Prueba runtime de mixin, cliente, servidor o jugador | NOT TESTED; pospuesta al candidato final |
| Regresiones generales de CMI | No repetidas, como se indicó; no son necesarias para este cambio focalizado |

El verificador comprueba descriptores estáticos del artefacto, pero no sustituye el weaving runtime. La regresión no simula Minecraft ni demuestra el resultado jugable de una escritura, disparo, explosión o protección territorial.

## Escenarios para QA del candidato final

- Arrancar servidor/cliente con Warnautics ausente y presente, confirmando que los mixins opcionales se omiten o aplican correctamente.
- Colocar cada tipo de BlockEntity; comprobar que el propietario puede configurar, otro jugador no, y que reemplazo, descarga/recarga y persistencia no restauran identidad desde coordenadas.
- Revisar la GUI y sincronización de las configuraciones nativas, incluidos Radar Settings, C4 y los bloques DropBomb sin propietario CMI.
- Conectar lanzador, controlador y radar en una red simple; probar cambio de propietario, controlador/radar reemplazado, red múltiple, contacto vencido y contacto cargado en dimensión distinta.
- Confirmar diplomacia FTB Teams en los casos permitidos y denegados; corroborar que municiones Warnautics no ganan neutralización ni el Aim-9 adquiere objetivos nuevos.
- Probar explosiones, C4, mina y scorch en territorio reclamado, no reclamado, MineColonies, chunks descargados y posiciones Sable; comprobar efectos secundarios, bloques y entidades.
- Reiniciar y repetir para verificar serialización, desmontaje y limpieza. Registrar también el desempeño y el cierre normal.

## Resultado

La implementación estática focalizada está lista para revisión en la rama de trabajo. **No es un GO funcional de 10.B ni una aprobación para publicación.** Las limitaciones de 09.C se conservan y las comprobaciones runtime quedan expresamente para el candidato final.

# CMI 0.2.0 — 09.C.2: actuación acotada de armamento montado sobre Sable

**Base:** `27ac3b7c272cfe467c13f6fda3b0b34bb856941a`
**Rama de entrega:** `develop/cmi-0.2.0`
**Alcance:** integración estática de los lanzamientos nativos de Warnautics que pueden validar la transformación de su frame contra la pose Sable actual. No es validación jugable.

## Dictamen

**GO acotado** para el contrato estático de Rocket Pod/Hydra 70 y el lanzamiento de Cruise Missile por radar desde Missile Launchpad, bajo las verificaciones descritas. CMI conserva los métodos de física, orientación, velocidad y creación de proyectil de Warnautics.

Esto no certifica funcionamiento dentro de Minecraft ni cierra todas las rutas de armamento montado. CIWS y Radar Spear no reciben actuación montada nueva. La política de neutralización de Aim-9 y la propiedad de DropBomb siguen pendientes.

## Transformación reutilizable

`MountedBlockReference.worldPointFromStoredPlotPosition` y `worldDirectionFromStoredPlotDirection` delegan en la pose viva `Pose3dc` de Sable (`transformPosition` y `transformNormal`). Rechazan valores no finitos, direcciones degeneradas y fallos de resolución; no contienen una segunda implementación de quaternion o física.

Warnautics llama a `SableDropCompat.resolveLaunch` para formar sus frames de lanzamiento. La guarda CMI llama al mismo contrato opcional y compara su punto y dirección con la transformación de la pose viva de Sable. También comprueba la dimensión, subnivel, componente cargado y posición física de spawn. Así el control no sustituye el cálculo nativo ni usa una coordenada almacenada como coordenada física.

Los callbacks de impacto de `SableFirstHit`, Radar Spear estructural y Radar Spear de área usan ahora el mismo helper al convertir el punto de impacto almacenado. Esto consolida el contrato geométrico compartido sin habilitar disparo/impacto administrado de Radar Spear sobre Sable. Las funciones comunes quedan disponibles para adaptadores futuros de Air War y CIWS; esos sistemas no se habilitan aquí.

## Rutas incorporadas

### Rocket Pod de aeronave — Hydra 70

El wrapper opcional de `RocketPodBlock.launchRocket(ServerLevel, BlockPos, BlockState): boolean` confirma que el estado y el BlockEntity siguen vigentes y cargados. Para una ruta montada exige una referencia Sable actual, coincidencia del UUID del subnivel hallado en la posición que Warnautics entrega a su resolver, y dueño confirmado por Sable Cleanup/CMI.

La boca nativa incluye dispersión aleatoria de `0.012 × (random − 0.5)` por eje: un máximo de `0.006` bloques por eje. La validación admite ese margen documentado y rechaza posiciones fuera de él. El método nativo sigue calculando velocidad del cuerpo, orientación y proyectil.

La atribución histórica se escribe solo dentro del ámbito síncrono de esa llamada, después de que `addFreshEntity` devuelva `true`, para el tipo exacto `cbc_more_content:hydra_70`, y tras revalidar la misma referencia y propietario. El ámbito se limpia en `finally`; no hay registro persistente o global nuevo. Fuera de Sable, el wrapper conserva la ruta nativa.

### Missile Launchpad — Cruise Missile

La ruta Sable requiere el modo radar, una referencia/propietario actuales, frame nativo coincidente y una red Create: Radars vigente con el único emisor acreditado por el binding existente. Se revalida el contacto cargado y actual mediante `CombatServices`; los objetivos de proyectil pasan por la política existente de neutralización y los contactos de entidad por la autorización de combate/diplomacia existente. Los objetivos dentro de Sable continúan bloqueados. El modo por coordenadas sigue cerrado para un lanzador montado.

La clase de lanzamiento y el punto de spawn permanecen nativos. La ruta terrestre mantiene el comportamiento ya integrado.

## Autoridad y protecciones preservadas

- Sable Cleanup sigue siendo la autoridad de propiedad de subniveles; no se recupera propiedad desde una coordenada.
- Los controles montados se rechazan si el dueño está ausente/provisional, el componente cambió, el chunk no está disponible o la pose/frame no se puede acreditar. No se cargan chunks.
- El Rocket Pod no obtiene una excepción diplomática al disparar: sus efectos continúan pasando por las protecciones existentes con atribución histórica del lanzamiento cuando la creación se confirma.
- La identificación de munición no concede neutralización. No se amplía la lista neutralizable para `hydra_70` ni `cruise_missile`.
- `allowAim9Target` y la política de neutralización no se modificaron. Aim-9 Sable permanece bloqueado.
- DropBomb carece de identidad de BlockEntity acreditable; su propiedad montada permanece pendiente y no se infiere.
- Los flags ejecutables de CIWS/Radar Spear montados sobre Sable permanecen desactivados.
- No se cambian daño, perfiles, guiado, alcance, potencia, física, diplomacia ni redes.

## Evidencia de dependencia

Warnautics CE 1.2.1 se contrastó con el JAR exacto:

`Create_Warnautics-1.2.1-mc.1.21.1.jar`

SHA-256: `99534470A8FD5AAA6E5465C73746D44485D3A0D493186EA5C4DAA3366B11DE19`

El bytecode confirma el descriptor estático `RocketPodBlock.launchRocket(ServerLevel, BlockPos, BlockState): boolean`, la llamada a `SableDropCompat.resolveLaunch`, la dispersión de boca y el `ServerLevel.addFreshEntity(Entity): boolean`. `MissileLaunchpadBlock.launch` llama al mismo resolver con su `BlockPos`, punto central desplazado 1.5 bloques en Y y orientación ascendente. La firma de los handlers corresponde al método estático y al receptor/argumento exactos del callsite envuelto.

## Validación focalizada

Con Java 21 y los fixtures fijados, pasó:

| Comprobación | Resultado |
|---|---|
| `verifyDependencies` invocado por Gradle | PASS |
| `compileJava` y compilación de regresiones | PASS |
| `mountedBlockReferenceRegression` | PASS |
| `radarSpearStructuralRegression` | PASS |
| `radarSpearBlastGeometryRegression` | PASS |
| `warnauticsIntegrationRegression` | PASS — 104 aserciones |
| `nativeConfigurationRegression` | PASS — 57 aserciones |
| `nativeControlsIntegrationRegression` | PASS — 31 aserciones |
| `sableOwnershipAdapterRegression` | PASS — 53 aserciones |
| `Verify-WarnauticsIntegration.ps1` sobre el JAR exacto | PASS — hash coincidente |
| `git diff --check` | PASS |

La regresión nueva cubre rechazo por identidad/dueño/frame ausente, ruta radar frente a coordenadas montadas, margen de dispersión documentado y conservación de neutralización. Estas verificaciones son compilación, políticas deterministas y contratos estáticos; no aplican los mixins dentro de Minecraft.

No se ejecutaron `clean build`, el `check` completo ni las 35 suites porque no hubo cambios que lo requirieran fuera de las regresiones relacionadas. No se inició Minecraft.

## Pendientes para el candidato final

- QA jugable de ensamblaje/desensamblaje, carga/descarga, cambio de propietario, spawn, orientación, velocidad y atribución de Rocket Pod en aeronaves Sable.
- Confirmar que las protecciones territoriales actúan sobre los efectos Hydra 70 durante colisión/impacto real y que la atribución persiste según el contrato de proyectil.
- Verificar en runtime la red Create: Radars y selección de contactos del Missile Launchpad montado.
- La actuación montada de CIWS y Radar Spear permanece no ejecutable hasta acreditar las referencias físicas y asociaciones nativas completas.
- Aim-9 y DropBomb continúan pendientes según su política de neutralización y propiedad, respectivamente.

No se inició 10.B ni se habilitó actuación montada adicional de Air War o CIWS.

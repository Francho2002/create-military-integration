# CMI 0.2.0 — Ciclo 09.C.2.1: Warnautics Launch Consistency

**Baseline:** `41d5851be3372d392ee9b033939d2dd0e2ace5dd`
**Estado:** GO estático para revisión de SOL.
**Siguiente ciclo:** 09.C.3 no iniciado.

## Artefacto contrastado

Se verificó el JAR exacto de Create: Warnautics CE 1.2.1:

- `Create_Warnautics-1.2.1-mc.1.21.1.jar`
- SHA-256: `99534470A8FD5AAA6E5465C73746D44485D3A0D493186EA5C4DAA3366B11DE19`
- Mod ID: `cbc_more_content`

## Correcciones

### Frame nativo realmente consumido

`WarnauticsNativeControls` ya no llama por reflexión a `SableDropCompat.resolveLaunch` para construir una segunda comprobación independiente. Los mixins envuelven el callsite real dentro de `RocketPodBlock.launchRocket` y `MissileLaunchpadBlock.launch`, llaman una vez al método original y validan el mismo `LaunchFrame` que Warnautics recibe.

La validación comprueba el componente y la referencia Sable vigentes, el endpoint usado por el resolver, los argumentos nativos, la dimensión del frame, su posición y orientación físicas, y que la posición final esté cargada y dentro de los límites. El Rocket Pod conserva su dispersión nativa: el ancla recibida debe permanecer dentro de ±0,006 bloques por eje, según la fórmula observada en el bytecode (`0.012 * (random - 0.5)`). La posición física se compara mediante las transformaciones compartidas de Sable. Así, un frame que conserve las coordenadas almacenadas del plot no pasa la validación.

El vector de velocidad de entrada debe ser cero como indica la llamada nativa. La velocidad resultante se conserva sin alterar la física de Sable; CMI comprueba que sea finita y deja su valor al resolver nativo.

### Objetivo y autoría histórica del Cruise Missile

El lanzamiento ahora mantiene un ámbito temporal ligado a la referencia actual del Missile Launchpad y a su propietario confirmado. La ruta radar exige un contacto UUID que resuelva a la entidad exacta cargada y autorizada. CMI revalida el contacto y su posición en el setter nativo de guidance, en `setTargetEntity` y antes de insertar el proyectil. Una caída a `selectedTargetPos` sin esa entidad exacta no completa el ámbito y no llega a consumir el misil.

Tras la aceptación de la entidad por `addFreshEntity`, la atribución histórica se escribe sobre ese Cruise Missile usando la identidad del lanzador vigente. Se eliminó la atribución asociada a `setController`, que podía identificar el radar en vez del lanzador. El control diplomático y de neutralización existente continúa decidiendo si el objetivo puede usarse; esta corrección no amplía la política de Aim‑9 ni las familias neutralizables.

### Resultado de spawn y consumo

Los handlers inspeccionan el booleano real de `addFreshEntity`. Si devuelve `false`, el ámbito aborta antes de que Warnautics pueda completar el lanzamiento:

- Rocket Pod devuelve `false`; el bytecode del `RocketPodBlockEntity.serverTick` comprueba ese resultado antes de vaciar el slot de la salva.
- Missile Launchpad retorna `NO_TARGET` antes de la llamada posterior a `setMissile(ItemStack.EMPTY)`.

Los ámbitos son de un solo uso, se guardan en una pila `ThreadLocal` para aislar llamadas anidadas y se retiran en `finally`, incluidas las rutas de rechazo y excepción.

## Evidencia estática y verificaciones

El bytecode fijado confirma los descriptores de ambos métodos, sus llamadas a `resolveLaunch(ServerLevel, BlockPos, Vec3, Vec3, Vec3)`, los setters de guidance/entidad del Cruise Missile y los callsites de `addFreshEntity`. También se comprobó el orden de consumo de munición respecto al resultado de lanzamiento.

`Verify-WarnauticsIntegration.ps1` pasó contra el JAR anterior. `javap` sobre las clases compiladas de CMI confirmó las firmas y aridades de los handlers `WrapMethod` y `WrapOperation` nuevos.

Compilación y regresiones relacionadas ejecutadas con Java 21, offline:

- `compileJava` y `compileTestJava`: PASS.
- `warnauticsIntegrationRegression`: PASS, 111 aserciones deterministas.
- `mountedBlockReferenceRegression`: PASS.
- `sableOwnershipAdapterRegression`: PASS, 53 aserciones.
- `nativeConfigurationRegression`: PASS, 57 aserciones.
- `nativeControlsIntegrationRegression`: PASS, 31 aserciones.
- `git diff --check`: PASS.

## Alcance de la conclusión

El resultado es una validación estática de contratos, bytecode, compilación y regresiones focalizadas. No se inició Minecraft y no se declara una prueba jugable ni se repitió la suite completa. Las validaciones runtime permanecen para QA del candidato final. La corrección no cambia física, perfiles, territorio, diplomacia ni política de neutralización.

Solicito revisión de SOL para cerrar 09.C.2.1. No iniciar 09.C.3 hasta recibir dictamen.

# CMI 0.2.0 — Ciclo 09.C.3: Mounted Radar Consistency

## Alcance y dictamen

Este cambio parte de `93914b7a0f1a68cee215238dd5cd7f5edbe3c71d` y cubre la separación de ámbitos Rocket Pod, la identidad persistente del vínculo nativo de radar, la protección del lanzamiento gestionado de Radar Spear y el bloqueo conservador de CIWS montado.

**Dictamen estático: GO condicionado.** El contrato común y las regresiones focalizadas pasan. El lanzamiento gestionado de Radar Spear y la actuación CIWS sobre Sable permanecen bloqueados porque el artefacto fijado no acredita el frame físico de disparo de Radar Spear y todavía no hay evidencia suficiente de geometría y reservas de CIWS. No se afirma compatibilidad jugable ni se habilitan esas actuaciones.

## Correcciones

### Aislamiento del paso nativo de Rocket Pod

La ruta `WORLD` de `WarnauticsNativeControls.withRocketPodLaunch` ahora abre un ámbito `NATIVE_PASSTHROUGH` alrededor de la llamada original y lo cierra en `finally`. La pila tipada `ScopedContextStack` hace que los resolutores consulten solamente el ámbito superior. Por ello, una operación terrestre anidada no puede heredar un ámbito montado exterior. Al salir, se restablece el contexto exterior aún vigente.

`WarnauticsIntegrationRegression` ejerce la pila y la política de ámbito, incluyendo enmascaramiento, restauración y limpieza.

### Asociación persistente con Create: Radars

`NativeRadarNetworkBinding` persiste una asociación versionada que contiene referencias `MountedBlockReference` para:

| Extremo | Evidencia persistida y revalidada |
| --- | --- |
| Consumidor | Referencia tipada y token de instancia del componente |
| Controlador | Referencia tipada y token de instancia del controlador |
| Radar | Referencia tipada y UUID nativo del emisor |

Cada resolución revalida la instancia de cada BlockEntity cargado, dimensión y posición resueltas, identidad de subnivel cuando existe, propietario confirmado de los tres extremos, consistencia con los campos de índice y pertenencia actual del radar al controlador mediante la API de Create: Radars. Se acepta únicamente el radar único asociado. No se cargan chunks ni se elige un radar arbitrario.

Las asociaciones antiguas que solo contienen posiciones o identidad parcial no obtienen autoridad. Deben volver a vincularse mediante la ruta autorizada. Las referencias `WORLD` mantienen la vinculación terrestre existente.

La escritura de tokens de instancia se prepara antes de modificar los datos persistentes, para evitar escrituras parciales cuando la asociación completa no se puede construir.

### Radar Spear montado

`RadarSpearAutomation.radarBinding` ahora obtiene consumidor, controlador y emisor desde la asociación completa y revalida la red nativa antes de usar sus contactos. `mountedOrUnknown` sigue deteniendo la automatización en subniveles Sable. La interfaz administrativa puede conservar una referencia de radar montado, pero esa referencia continúa siendo no ejecutable.

Se inspeccionó el JAR fijado de Warium CE 1.0.4. En `MissileHardpointFireProcedure`, la fábrica devuelve el proyectil, el procedimiento establece posición y velocidad, y luego realiza la cuarta llamada a `BlockWeaponRecoil.spawn`. El método `BlockWeaponRecoil.spawn` llama a `Level.addFreshEntity` y después a `SableRecoil.apply` con la posición del bloque. No contiene una transformación verificable del proyectil mediante `setPos`, `setDeltaMovement`, `resolveLaunch` o `Pose3dc.transform`.

Esa evidencia no permite demostrar que la posición y velocidad iniciales del proyectil estén expresadas en el frame físico vigente del subnivel. `RadarSpearLaunchMixin` pasa ahora el tipo nativo exacto `Weapon` al consumidor del hook. `RadarSpearBridge.captureLaunch` acepta para gestión solo la familia `MISSILE` y rechaza un lanzamiento gestionado Sable sin evidencia de frame con `mounted_native_spawn_frame_unverified`. La ruta nativa no gestionada de Warium conserva su comportamiento.

No se introdujo una transformación especulativa ni se cambió la física del proyectil. La transformación geométrica de `MountedBlockReference` sigue siendo la referencia autorizada para posiciones de plots, pero no basta para validar el origen de lanzamiento: el bytecode no acredita el offset de boca ni que el callsite use el mismo punto transformado.

### CIWS

CIWS resuelve el vínculo de radar mediante la nueva asociación de consumidor, controlador y emisor. Las rutas actuales de vinculación y actuación montada pasan por `CiwsPolicy.mountedActuationAllowed` sin acreditar ni geometría de boca ni identidad de reservas, por lo que permanecen cerradas. La ruta terrestre conserva sus validaciones existentes. Las referencias administrativas a radares montados no se convierten en permisos de actuación.

## Regresiones y evidencia

Se ejecutó con OpenJDK 21.0.11:

```powershell
.\gradlew --offline --no-daemon `
  -PmodpackDir='C:\Users\panch\AppData\Local\Temp\cmi-cycle10a2-41251863\profiles\A\server\mods' `
  -PcandidatesDir='C:\Users\panch\AppData\Local\Temp\cmi-cycle10a2-41251863\candidates' `
  compileJava nativeControlsIntegrationRegression cbcCompatibilityRegression `
  radarSpearModeRegression ciwsPolicyRegression ciwsCoordinationRegression `
  mountedBlockReferenceRegression warnauticsIntegrationRegression `
  wariumCompatibilityRegression jar
```

| Comprobación | Resultado |
| --- | --- |
| `compileJava` y `jar` | PASS |
| `nativeControlsIntegrationRegression` | PASS, 32 aserciones deterministas |
| `cbcCompatibilityRegression` | PASS, 37 aserciones |
| `radarSpearModeRegression` | PASS |
| `ciwsPolicyRegression` | PASS |
| `ciwsCoordinationRegression` | PASS, 12 escenarios deterministas |
| `mountedBlockReferenceRegression` | PASS |
| `warnauticsIntegrationRegression` | PASS, 115 aserciones deterministas |
| `wariumCompatibilityRegression` | PASS, 74 aserciones |
| `Verify-RadarSpearBytecode.ps1` contra Warium CE 1.0.4 | PASS |
| `git diff --check` | PASS |

El verificador exacto acredita los descriptores del hook, el ordinal de la llamada `spawn`, el orden de sustitución del hardpoint y la ausencia de transformación física dentro de `BlockWeaponRecoil.spawn`. Es evidencia estática y no aplica mixins en Minecraft.

JAR de salida `build/libs/create-military-integration-0.1.0-dev.jar`:

- Tamaño: **759.050 bytes**
- SHA-256: `34210FA6CE466E749B4381C17205CF314DEF886548946278461E1C452704156D`

JAR auditado de Warium CE:

- SHA-256: `AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E`

## Limitaciones y siguiente evidencia necesaria

- No se inició Minecraft ni se hicieron pruebas jugables.
- Sigue sin acreditarse el frame físico efectivo del proyectil Radar Spear al salir de un componente Sable. Se requiere una integración que observe el frame realmente consumido por el lanzamiento nativo y lo contraste con la pose vigente, respaldada por el contrato exacto del mod.
- CIWS montado continúa bloqueado hasta acreditar la geometría real de disparo y la identidad/limpieza de las reservas bajo sustitución, descarga y cambio de propietario.
- Persistencia de NBT copiado externamente no demuestra por sí sola continuidad física. La sustitución ordinaria se rechaza por referencias e identidad; no se añade un registro global.
- No se ejecutaron las 35 suites completas ni verificadores ajenos a los cambios focalizados.

No se modificaron Air War, Aim-9 ni DropBomb. No se inició 09.C.4.

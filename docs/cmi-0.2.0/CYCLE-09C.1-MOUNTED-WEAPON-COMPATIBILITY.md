# CMI 0.2.0 — 09.C.1: compatibilidad administrativa de armamento montado

**Rama destino:** `develop/cmi-0.2.0`
**Base de trabajo:** `e61ee39d754c9387a59a56fb71a172cf408e3a2a` — integración estática de Warnautics publicada.
**Alcance:** compatibilidad administrativa y de identidad para componentes cargados en plots Sable. No es validación jugable ni habilitación de actuación militar montada.

## Dictamen

**GO acotado** para la captura y revalidación de identidad montada y para las escrituras de configuración autorizadas descritas aquí. Se reutilizan `MountedBlockReference`, `MountedComponentIdentity`, `SableOwnershipAdapter` y `NativeConfigurationService`.

**NO-GO** para declarar operativo sobre Sable cualquier controlador automático o ruta de lanzamiento cubierta por esta revisión. CIWS, Radar Spear automático y los lanzamientos de Warnautics desde plots siguen cerrados cuando no se puede acreditar la transformación física de su emisor, trayectoria y endpoints. La autorización administrativa de un componente no concede permiso de combate ni de modificación territorial.

## Cambios

### Referencia actual de un componente cargado

`MountedBlockReference.currentForLoadedComponent` construye una referencia desde la instancia exacta del `BlockEntity` que ya está cargada. Para un componente dentro de un plot:

1. Comprueba hilo del servidor, chunk cargado e instancia actual.
2. Obtiene el UUID del subnivel y la propiedad confirmada de Sable Cleanup.
3. Invierte la traducción de chunk almacenado a local y exige ida y vuelta exacta.
4. Lee la identidad versionada, dimensión y familia del componente.
5. Resuelve de nuevo la referencia y exige la misma instancia y posición almacenada.

No carga chunks, no acuña identidades y no usa una coordenada sola como autoridad. Sable Cleanup, no un `cmiOwner` copiado en el bloque, es la fuente del dueño montado. Fallos de pose, identidad, propiedad o resolución devuelven referencia ausente.

### Configuración Warnautics

Los payloads de configuración Warnautics y de ajustes de los tres componentes de radar permitidos pasan ahora por `currentForLoadedComponent` y `NativeConfigurationService.authorize`. La escritura exige jugador de servidor autenticado, componente y tipo exactos, dueño actual confirmado, distancia a la posición física transformada, misma dimensión e instancia sin reemplazo. No se exige OP.

La ruta de configuración de DropBomb permanece fuera de este permiso montado: el bloque no ofrece una identidad de `BlockEntity` acreditable y su propietario no está integrado.

### Controles existentes de CMI

- Las interacciones de componente aceptan referencia Sable solamente para el compacto CIWS y los estados cargado/vacío de Radar Spear.
- El propietario vigente puede desactivar CIWS en un compacto montado. Se borra su estado de modo temporal sin reutilizar la posición de almacenamiento como clave de reserva física.
- Se puede conservar y cambiar la configuración contextual existente del hardpoint Radar Spear con autorización de su dueño actual. Activar automático se rechaza.
- La ruta de lanzamiento administrada de Radar Spear comprueba instancia, dueño y dueño de la configuración. En Sable se rechaza porque el contrato auditado no acredita la transformación física de la posición de spawn del proyectil. El modo nativo no recibe autoridad CMI por este cambio.

## Matriz de compatibilidad

| Sistema | Resoluble ahora | Límite conservado |
|---|---|---|
| Configuración de componentes Warnautics con BE | Sí, para IDs auditados y solo tras autorización de referencia Sable actual | No habilita lanzamiento, selección de objetivos ni daño desde Sable |
| Configuración de radar de Create: Radars por payload Warnautics | Sí, para los tres tipos auditados y el dueño actual del componente | No convierte el controlador Sable en miembro probado de una red nativa ni enlaza un consumidor militar |
| Compact CIWS | Desactivación autorizada y limpieza del modo temporal | Encendido/disparo Sable sigue rechazado; el radar enlazado no acredita la asociación nativa necesaria y la coordinación usa coordenadas físicas |
| Radar Spear | Persistencia contextual de perfil/modo autorizada | Auto permanece bloqueado; disparo gestionado desde Sable se rechaza por spawn físico no acreditado; no se infieren tracks de una referencia almacenada |
| Air War Rocket Data Link | Ningún cambio de actuación | `Endpoint` y los registros actuales no guardan el contrato Sable completo (UUID de subnivel, posición local e identidad montada de ambos extremos); no se habilita enlace/actuación por coordenadas antiguas |
| Air War antiaéreo | Ningún cambio de actuación | El filtro original no demuestra posición física de emisor/proyectil ni su continuidad al disparar desde un plot |
| Aim-9 | Ninguna ampliación | El reconocimiento de munición no concede permiso de neutralización; todos los nuevos tipos Warnautics, incluido Aim-9, permanecen fuera de la política existente |
| DropBomb | Ningún cambio de propiedad | No hay BE/identidad de componente acreditada. La ruta nativa de configuración por clave de bloque se conserva fuera de Sable y no se presenta como propiedad CMI |

## Protección territorial y diplomacia

Las nuevas escrituras son administrativas y no crean excepciones de combate. Las decisiones de objetivos siguen usando `CombatServices` y las políticas existentes de FTB Teams, neutralización, protección FTB/MineColonies y Sable. Los objetivos dentro de Sable que las rutas Warnautics ya rechazaban siguen rechazados. No se transformaron coordenadas de plots para consultar claims ni se añadieron permisos por alianza, propiedad o nombre de lista nativa.

La persistencia no se completa con una migración de coordenadas: para cada operación se vuelve a resolver dueño, identidad y componente. Registros antiguos sin identidad montada, referencias copiadas o endpoints sustituidos permanecen no autorizados.

## Validación ejecutada

Con Java 21 y los fixtures locales fijados:

```text
compileJava
mountedBlockReferenceRegression
nativeConfigurationRegression
nativeControlsIntegrationRegression
radarSpearModeRegression
guidedMunitionsIntegrationRegression
sableOwnershipAdapterRegression
automaticWeaponIntegrationRegression
warnauticsIntegrationRegression
projectExplosiveCompatibilityRegression
radarSpearStructuralRegression
radarSpearBlastGeometryRegression
ftbDiplomacyRegression
ftbDiplomacyIntegrationRegression
ftbTerritoryRegression
ftbOperationalPolicyRegression
```

Resultado: **BUILD SUCCESSFUL**. La regresión de Warnautics pasó con **95 assertions**; `NativeConfigurationRegression` con 57, `NativeControlsIntegrationRegression` con 31, `GuidedMunitionsIntegrationRegression` con 53, `SableOwnershipAdapterRegression` con 53, `AutomaticWeaponIntegrationRegression` con 36, `FtbDiplomacyRegression` con 44, `FtbDiplomacyIntegrationRegression` con 61, `FtbTerritoryRegression` con 86 y `FtbOperationalPolicyRegression` con 42. También pasaron las regresiones estructural/geométrica de Radar Spear, referencias, modo Radar Spear y compatibilidad de Project: Explosive.

`git diff --check`: PASS. Estas comprobaciones son compilación y regresiones deterministas/estructurales. No prueban el weaving runtime, transformación física en un mundo activo, persistencia tras ensamblar/desensamblar, ni comportamiento jugable. Esas pruebas quedan para el candidato final y Ciclo 10.

## Deuda y restricciones pendientes

1. Acreditar spawn, trayectoria y colisión física de cada arma lanzada desde Sable, con coordenadas físicas vigentes y salvaguardas territoriales en el momento del efecto.
2. Diseñar, auditar y migrar de forma fail-closed el contrato persistente de ambos endpoints de Air War antes de permitir motores enlazados sobre subniveles.
3. Auditar asociación efectiva del consumidor CIWS/Radar Spear a Create: Radars antes de habilitar automatización.
4. Mantener sin cambios la política de neutralización del Aim-9.
5. Mantener pendiente la propiedad de DropBomb.

No se inició el Ciclo 10.B, no se ejecutó Minecraft y no se modificaron mundos, dependencias ni JAR originales.

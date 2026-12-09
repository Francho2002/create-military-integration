# CMI 0.2.0 — Cycle 05.C.1: Guidance Persistence Consistency

## Alcance y referencia

- Rama: `develop/cmi-0.2.0`.
- Baseline: `98ca7aa1d6d5b5cce2374a8baebdc753496d6df8`.
- Dependencias sin cambios; `verifyDependencies --offline` comprobó el conjunto fijado.
- CBC Neo Warfare inspeccionado: `cbcmodernwarfare-0.0.6v+mc.1.21.1-neoforge.jar`, SHA-256 `F8BBFCB4766F08A88C773A60AA154C4EB9704F974266E00F00569C765667A348`.
- NeoForge comprobado: `21.1.265`; el artefacto local `neoforge-21.1.265-sources.jar` tiene SHA-256 `5545AC3D77B0C09E55A285760A70975AC4B3E1D84658AC2C323B503878A3A668`.

## Corrección del formato serializado

La configuración contextual modifica el compuesto devuelto directamente por `BlockEntity.getPersistentData()`. NeoForge 21.1.265 serializa ese compuesto bajo la clave raíz `NeoForgeData`; por tanto, `StructureBlockInfo.nbt()` contiene el NBT completo de la BlockEntity, no el compuesto personalizado aislado. `MunitionsLauncherBehavior.write()` conserva ese NBT completo en `Data`, y `read()` lo vuelve a colocar en `StructureBlockInfo`.

`GuidanceMode.fromPersistentData()` lee el compuesto personalizado directo usado por la BlockEntity activa o la entidad de un proyectil. `GuidanceMode.fromSerializedBlockEntity()` lee exclusivamente `NeoForgeData` del NBT completo. La ausencia legítima del tag o de esa clave significa modo `NATIVE`; si `NeoForgeData` está presente con un tipo que no es compuesto, el estado es `INVALID`. Las claves CMI que aparezcan como hermanas de `NeoForgeData` se ignoran. No se altera el formato de NeoForge ni se crea otra estructura de persistencia.

`LauncherSupport.configurationMode()` y `LauncherSupport.inspect()` pasan la información de guiado a través del mismo `configurationForGuidanceInfo()` y el mismo decoder del NBT serializado. Los valores malformados o contradictorios continúan fallando cerrados. La prueba unitaria invoca el decoder de producción con el NBT completo de la BlockEntity; la ruta exterior de cada método se verificó estáticamente y mediante la delegación común, no mediante instanciación de una contraption en un mundo cargado.

## Guiado nativo y separación de estado

- Un `InfraredSeekerGuidanceBlock` puede conservar los modos explícitos existentes `NATIVE`, `MANAGED` e `INTERCEPTOR`, además de la lectura compatible de `cmiInterceptor` histórico dentro de `NeoForgeData`.
- `ManualCommandGuidanceBlock` y `OpticalCommandGuidanceBlock` sin opt-in CMI se mantienen `NATIVE`. Un modo gestionado explícito sobre esos bloques incompatibles se rechaza. CMI no añade soporte a sus sistemas nativos.
- La configuración persistente del buscador se lee/escribe mediante su `getPersistentData()` y se serializa en `NeoForgeData`. Los datos de un lanzamiento en curso (`cmiManagedGuidance`, designación, objetivo y atribución) pertenecen al NBT de la entidad proyectil y usan el decoder directo, no el decoder de BlockEntity.
- `LauncherCoordinator` sigue requiriendo un modo gestionado explícito del buscador instalado y compara ese modo con la inspección actual antes de actuar. La propiedad histórica de la montura no vuelve a ser una fuente de configuración.
- No se modificaron guiado, física, balística, permisos, neutralización, perfiles ni mixins.

## Evidencia y límites

El formato se verificó contra las fuentes de NeoForge 21.1.265 y el bytecode del JAR exacto de CBC Neo Warfare indicado arriba. La implementación de `MunitionsLauncherBehavior.read()` usa `getCompound("Data")`; la API de CompoundTag puede normalizar un valor `Data` de tipo incorrecto a un compuesto vacío antes de que CMI reciba el `StructureBlockInfo`. CMI no cambia ese formato de terceros. La regresión cubre `NeoForgeData` malformado una vez recibido el NBT completo, pero no puede detectar esa normalización previa del campo `Data`.

No se ejecutaron Minecraft ni las APIs de lectura/escritura sobre un mundo con registros de bloques. Construir bloques/BlockEntities reales requiere bootstrap de registries y mundo, lo que queda fuera de este ciclo. La regresión usa fixtures NBT completos con `id` y coordenadas; esto prueba el decoder y los criterios de producción, no el round-trip runtime de los registradores de NeoForge/CBC.

## Regresiones y validación

`GuidedMunitionsIntegrationRegression` pasó con **53 aserciones deterministas**, incluyendo NBT sin `NeoForgeData`, compuesto vacío, los tres modos, el boolean histórico dentro del compuesto correcto, tipo malformado, contradicciones, datos nativos no relacionados, y guiado manual/óptico nativo o rechazado según el opt-in.

Las **30 suites** de `check --offline` pasaron: `automaticWeaponIntegrationRegression`, `betterTargetingIntegrationRegression`, `cbcCompatibilityRegression`, `ciwsCoordinationRegression`, `ciwsMotionRegression`, `ciwsPolicyRegression`, `ftbDiplomacyIntegrationRegression`, `ftbDiplomacyRegression`, `ftbOperationalPolicyRegression`, `ftbTerritoryRegression`, `geometryIntersectionRegression`, `guidanceModeRegression`, `guidedMunitionsIntegrationRegression`, `managedGuidanceNbtRegression`, `mountedBlockReferenceRegression`, `nativeConfigurationRegression`, `nativeControlsIntegrationRegression`, `operationalCoreRegression`, `projectExplosiveCompatibilityRegression`, `projectExplosiveInterceptionRegression`, `projectExplosivePermitRegression`, `radarSpearBlastGeometryRegression`, `radarSpearImpactRegression`, `radarSpearLockRegression`, `radarSpearModeRegression`, `radarSpearStructuralRegression`, `sableOwnershipAdapterRegression`, `safetyPerformanceRegression`, `shipOwnershipRegression` y `shotContextRegression`.

- `verifyDependencies --offline`: PASS.
- `clean build --offline`: PASS.
- `check --offline`: PASS, 30 suites.
- `git diff --check`: PASS.
- Juego/runtime: no ejecutado por restricción del ciclo.

## Archivos modificados y artefacto

Fuentes ajustadas: `GuidanceMode.java`, `LauncherSupport.java`, `ManagedGuidanceData.java` y `NativeBlockControls.java`. Regresión ampliada: `GuidedMunitionsIntegrationRegression.java`.

JAR: `build/libs/create-military-integration-0.1.0-dev.jar`

Tamaño: **482.387 bytes**

SHA-256: `DC583BCEC2FE43202A5735B9E34845F971A3D3BC808465EBC769C29427B17FAE`

El artefacto no está instalado ni publicado. La confirmación y el push del cambio se registran en la entrega del ciclo.

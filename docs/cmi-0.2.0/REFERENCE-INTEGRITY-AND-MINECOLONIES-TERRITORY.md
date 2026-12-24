# Integridad de referencias y territorio de MineColonies

## Alcance

Trabajo focalizado sobre la identidad persistente y la protección territorial. La actuación montada de Radar Spear y CIWS permanece bloqueada. No se modificaron sus mecanismos de actuación ni la física original.

## Referencias y persistencia

- Las referencias terrestres persistentes incorporan la identidad del componente, su familia, dimensión y propietario confirmado. La posición sola sigue disponible para localizar un componente, sin acreditar continuidad.
- La resolución contrasta la identidad del componente cargado. La autorización vuelve a comprobar el propietario vigente. Las asociaciones persistentes requieren evidencia completa de sus tres extremos y del mismo propietario.
- Una colocación observada revoca la identidad copiada antes de su confirmación. Solo una colocación autenticada, confirmada y con propietario compatible puede generar una identidad nueva. La revocación impide utilizar el propietario copiado mientras la colocación esté pendiente o rechazada. También se revoca la identidad administrativa específica de Air War para evitar reutilizar enlaces copiados.
- Los datos se conservan en `BlockEntity.getPersistentData()`. En el NBT completo de NeoForge corresponden a `NeoForgeData`. Las pruebas verifican que los campos raíz no acreditan identidad y que los campos ajenos se conservan.
- Las referencias antiguas basadas solo en posición se leen como ubicaciones y no recuperan autoridad automáticamente. Se requiere una nueva vinculación legítima entre componentes con identidad acreditada. Los componentes antiguos sin identidad necesitan una transición de colocación acreditada. No se realiza una migración global.
- Sable Cleanup conserva la autoridad de propiedad de subniveles. Los plots, las dimensiones incorrectas y las referencias no resolubles no se convierten en posiciones terrestres autorizadas.

Una copia externa del NBT realizada sin pasar por una colocación observada puede duplicar metadatos. Sin un registro global ni evidencia adicional de continuidad física, esta copia no se puede distinguir siempre de una restauración legítima. La validación de propietario y ubicación sigue siendo obligatoria. El ensamblaje, la recarga y la restauración real requieren QA en Minecraft.

## MineColonies

El artefacto fijado `minecolonies-1.1.1403-1.21.1.jar` tiene SHA-256 `C8D4373FFC8A76638C8EDF2BB6716F9209599032209C48D0D559B787F69A0561`. La inspección de `ColonyManager.isCoordinateInAnyColony` muestra que utiliza `Level.getChunkAt` y `ColonyUtils.getOwningColony`, que consulta la información nativa de reclamaciones por dimensión y chunk.

`MineColoniesTerritory` utiliza la comprobación física compartida, que verifica hilo del servidor, límites físicos, chunk ya cargado y ausencia de plot antes de consultar la API. FTB Chunks utiliza la misma comprobación para sus consultas territoriales. Un resultado reclamado o indeterminado bloquea el efecto. Una posición física no reclamada conserva las demás comprobaciones de FTB Chunks y CMI. No se conceden excepciones por diplomacia ni se atribuye propiedad de la colonia al actor.

La consulta compartida se utiliza en las rutas existentes de protección de entidades, tránsito, explosiones, modificaciones de mundo y edición con Cutters. No se añaden tickets ni se cargan chunks para resolverla. Ante error de la API se aplica el bloqueo conservador. La granularidad procede de la API nativa por chunk.

## Verificación

Se compiló con Java 21 y dependencias locales. Se ejecutaron las regresiones focalizadas de referencias, configuración, asociaciones, territorio y protecciones compartidas. Son pruebas deterministas y estructurales. La integración jugable, los eventos de colocación y el comportamiento tras reiniciar quedan pendientes de QA. No se inició Minecraft ni se modificaron instalaciones o dependencias.

Pasaron `verifyDependencies`, `compileJava`, las nueve suites focalizadas y `git diff --check`. El JAR compilado `create-military-integration-0.1.0-dev.jar` mide 762814 bytes y tiene SHA-256 `C579E3CF87E6BD68FE42B1F0DB8A133980E7EFC6835108E6F56C182EF8630A5A`.

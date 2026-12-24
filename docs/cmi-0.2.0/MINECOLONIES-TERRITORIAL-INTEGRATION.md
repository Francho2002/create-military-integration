# Integración territorial de MineColonies

## Alcance y autoridad

La integración lee el índice nativo de colonias de MineColonies 1.1.1403 para Minecraft 1.21.1. El SHA-256 verificado del JAR es `C8D4373FFC8A76638C8EDF2BB6716F9209599032209C48D0D559B787F69A0561`, igual al fijado en `dependency-hashes.properties`.

`MineColoniesTerritory` identifica la colonia por dimensión e ID nativo, conserva su nombre y comprueba que la entrada de propietario, el rango propietario único y `getOwner()` coincidan. El equipo efectivo se resuelve de nuevo a través de FTB Teams para cada decisión. No se guarda una copia de la diplomacia ni se crean claims de FTB. Un propietario sin equipo resoluble, una reclamación contradictoria o una posición indeterminada no otorgan permisos.

El índice consultado es `IColonyManager.getClaimData(dimension, ChunkPos)`. El bytecode de `ColonyManager`, `ColonyUtils` y `ChunkClaimData` confirma su uso nativo por chunk. Se consulta únicamente una posición física ya cargada; no se solicitan chunks ni tickets. Las coordenadas de almacenamiento de Sable no se tratan como posiciones físicas.

## Política y conflictos

| Situación | Resultado |
| --- | --- |
| Colonia identificada sin claim FTB superpuesto | Para editar o acceder a una construcción se exige permiso nativo de la colonia y una decisión diplomática actual compatible. |
| Colonia y claim FTB del mismo equipo efectivo | Se exige además el permiso de interacción nativo de FTB Chunks para la acción concreta. |
| Claims de equipos distintos, datos contradictorios o identidad desconocida | Se deniega la edición; no se crea una excepción por guerra. |
| Territorio fuera de una colonia | Esta capa no modifica la decisión de los demás sistemas. |
| Posición de plot, chunk no disponible o datos no resolubles | No se usa la posición como prueba de territorio físico. La protección nativa y las restricciones existentes siguen vigentes. |

Los eventos de rotura, colocación y acceso a construcciones usan los permisos nativos `BREAK_BLOCKS`, `BREAK_HUTS`, `PLACE_BLOCKS`, `PLACE_HUTS` y `ACCESS_HUTS`. Se respeta la cancelación de otros sistemas. Las colocaciones múltiples tienen un límite de 128 posiciones. La interacción de Cutters conserva la comprobación de rotura de FTB y la mano real. Las protecciones territoriales existentes para efectos gestionados siguen siendo conservadoras.

Las declaraciones y la política territorial de CMI siguen procediendo de FTB Teams. La entrada en una colonia puede enviar el aviso existente de CMI al equipo propietario, con el limitador de avisos compartido. No se generan relaciones, comandos ni claims. Los permisos de administración de una colonia no se transforman en autorización general para otros efectos.

## Mapa

`ColonyMapService` entrega al cliente una lista limitada de centros y nombres de las colonias de la dimensión actual para las que el jugador tiene el permiso nativo `MAP_BORDER`. El servidor autentica la solicitud, limita su frecuencia y restringe la respuesta a 256 marcadores. El cliente utiliza `MapIconEvent` de FTB Chunks para mostrar campanas con nombre en el mapa y minimapa. Los marcadores no son claims ni consumen cuota; no modifican las fronteras. La representación inicial muestra centros, sin polígonos de perímetro. La lista se refresca al abrir el mapa y periódicamente mientras permanece abierto.

## Componentes antiguos

El propietario confirmado puede agacharse e interactuar con la mano principal vacía sobre una construcción nativa de su colonia. Tras la interacción, el servidor vuelve a comprobar jugador, alcance, instancia cargada, colonia, registro nativo de la construcción y permiso `MANAGE_HUTS`. Solo entonces puede crear un identificador administrativo nuevo en `NeoForgeData`. La posición y el NBT por sí solos no acreditan propiedad ni continuidad.

El marcador es información administrativa auxiliar. Al leerlo se vuelve a contrastar la construcción con el registro nativo y el propietario vigente. Las colocaciones observadas y confirmadas eliminan marcadores copiados. Una copia externa de NBT que no pase por el evento de colocación puede ser indistinguible de una restauración legítima en la misma posición; el marcador no concede permisos. Los componentes sin evidencia nativa suficiente permanecen sin acreditar y requieren un mecanismo legítimo específico. No se hace una migración global.

## Configuración y límites

Se mantienen `enablecolonyprotection = true` y `pvp_mode = false` en la configuración de MineColonies. No se modifican configuraciones instaladas. La protección nativa continúa activa. Antes de sustituirla deberán validarse en QA los eventos de interacción, los permisos por rango, los conflictos con FTB, las protecciones independientes de entidades y las operaciones especiales de MineColonies. Esta entrega añade restricciones y representación administrativa; no certifica que sea seguro desactivar toda la protección nativa.

El orden real de eventos, la visualización y actualización de iconos, las interacciones nativas y la persistencia tras reiniciar requieren pruebas jugables del candidato final. No se iniciaron Minecraft ni servidores para esta entrega.

## Validación focalizada

Con Java 21 se ejecutaron `verifyDependencies`, `compileJava`, `mineColoniesTerritoryRegression`, `wariumStructuralProtectionRegression`, `ftbTerritoryRegression`, `nativeConfigurationRegression` y `mountedBlockReferenceRegression` en modo offline. Pasaron las 42 aserciones territoriales nuevas y las comprobaciones de reacreditación, además de 157, 86 y 58 aserciones de las suites de Warium, FTB y configuración nativa, respectivamente. También pasó la regresión de referencias montadas. `git diff --check` pasó.

Las regresiones ejercitan la clasificación de reclamaciones, identidad, cambios de equipo, conflictos, permisos independientes, serialización de marcadores y reacreditación. La inspección de bytecode verificó las firmas de las API nativas de colonia, permisos y mapa. Estas pruebas son deterministas y estructurales. La aceptación jugable queda pendiente.

# Estado de implementación — CMI 0.2.0-RC1

## Dictamen actual

El candidato RC1 está preparado para revisión estática de Sol. El cambio de esta entrega actualiza la versión del mod y consolida documentación. No añade funciones de producción ni cambia las políticas militares, territoriales, diplomáticas o la configuración de MineColonies.

La compilación y la verificación de las dependencias fijadas pueden acreditarse para este artefacto. **No hay validación jugable completa del JAR RC1.** El GO condicionado de 10.A.3 autorizó la secuencia de desarrollo y conservó las pruebas manuales pendientes como deuda. No convierte esas pruebas en PASS. La publicación final y el despliegue siguen pendientes de QA y de revisión de Sol.

El inventario exacto de bytes del JAR RC1 y la comparación con KxCraft están en [RELEASE-CANDIDATE-0.2.0-RC1.md](docs/cmi-0.2.0/RELEASE-CANDIDATE-0.2.0-RC1.md).

## Funcionalidades implementadas

| Área | Estado acreditado | Límite importante |
| --- | --- | --- |
| Configuración nativa | Operaciones tipadas y autorizadas en el servidor. Los componentes terrestres usan propiedad vigente e identidad del componente. La configuración de propietario legítimo no requiere OP. | Un dato NBT copiado o una identidad sin continuidad acreditada no concede propiedad. |
| Diplomacia | FTB Teams es la autoridad de relaciones de CMI. Los consumidores aplican las políticas existentes de combate, tránsito, daño estructural y neutralización. | Listas nativas de mods no crean relaciones diplomáticas ni permisos. Identidad o territorio indeterminados se resuelven de forma conservadora. |
| MineColonies | La colonia se resuelve con registros nativos por dimensión y chunk, ID, nombre y propietario. El equipo FTB del propietario se consulta al decidir. CMI integra ediciones, interacciones, recolección, explosiones y defensa territorial con permisos nativos. | enablecolonyprotection = true y pvp_mode = false permanecen intactos. La protección nativa no fue desactivada. La cobertura de acciones a distancia ajenas a los callsites acreditados no se presume. |
| Mapa de colonias | Los bordes reales se representan en la capa del mapa de FTB Chunks con nombres, sin crear claims ni consumir cuota. | Orden, sincronización y presentación visual requieren QA de cliente. |
| CBC y Neo Warfare | Se conservan los controles nativos, las restricciones de armamento y la coordinación CIWS terrestre autorizada. Los modos y datos inválidos no habilitan actuación. | CIWS montado sobre Sable permanece bloqueado. |
| Warium CE | Las protecciones territoriales localizadas abarcan las rutas verificadas de explosión, mutación de bloques y efectos de entidad. Las nubes tóxicas conservan la diferencia entre procedencia militar y ambiental. | No se declara protección universal de efectos no inspeccionados. Cuatro errores de recetas Warium observados en runtime se mantienen como incidencia de la dependencia. |
| Project: Explosive | Adaptadores opcionales localizados restringen efectos verificados y conservan las políticas de territorio y protección independientes. | Sigue opcional. La integración experimental Mk 82/Mk 84 continúa desactivada. No se declara cobertura universal de efectos diferidos ni secundarios. |
| Air War | Se conservan menús, herramientas, enlaces y comportamiento original. Se integran autorizaciones administrativas y protecciones localizadas. | Los dos handlers antiaéreos tienen evidencia de aplicación de mixins en arranques C/D anteriores. Su ejecución funcional, escrituras autorizadas y rechazo a otro propietario siguen sin probarse. La actuación no acreditada sobre Sable permanece cerrada. |
| Warnautics CE 1.2.1 | Integración estática opcional para autorización de configuraciones nativas, diplomacia, selección restringida y protección localizada de efectos. Las rutas montadas de Rocket Pod/Hydra 70 y Cruise Missile por radar tienen GO estático acotado en 09.C.2 y 09.C.2.1. Se conserva la física nativa. | DropBomb conserva su flujo nativo porque no hay identidad persistente acreditable del componente. La política de neutralización de Aim-9 no se amplió. Las rutas Warnautics montadas carecen de prueba jugable y no implican compatibilidad general. Las pruebas funcionales de 10.B están pospuestas al candidato final. |
| Geometría Sable | MountedBlockReference, MountedComponentIdentity y Sable Cleanup aportan contratos de referencia, posición física e identidad. Se rechazan referencias no resolubles y chunks ausentes. | La propiedad de subnivel no es permiso general. Copias externas de NBT pueden impedir acreditar continuidad. |

## Sistemas bloqueados o pendientes

- **CIWS sobre Sable:** sin actuación. Faltan evidencia suficiente de geometría de disparo y reservas, y QA de ciclo de vida.
- **Radar Spear sobre Sable:** el lanzamiento gestionado sigue bloqueado porque no se acreditó el frame físico realmente consumido por el método original.
- **Air War sobre Sable:** las referencias y controles administrativos no prueban actuación funcional montada. No se habilita por un cambio aislado de permisos.
- **Aim-9:** reconocer una munición Warnautics no la vuelve neutralizable. La lista autorizada vigente no se amplió.
- **DropBomb:** los seis tipos revisados carecen de BlockEntity/identidad CMI de propietario. Su interacción conserva la clave y validación nativas y no se anuncia como propiedad CMI.
- **Componentes heredados:** permanecen sin reacreditar cuando no existe evidencia independiente de propietario. CMI no toma propiedad de coordenadas, NBT histórico, proximidad o nombre de facción.
- **Opcionales Project: Explosive y Air War:** su ausencia debe seguir siendo compatible con la carga opcional. El candidato RC1 completo no ha recibido una matriz runtime final presente/ausente.

## Validación runtime y deuda de QA

Los informes 10.A.2 y 10.A.3 corresponden a artefactos y etapas previas. Los cuatro perfiles dedicados A–D alcanzaron arranque, carga/guardado de mundo descartable y segundo arranque en 10.A.2. En C y D se observó la aplicación runtime de dos mixins de Air War. El cliente quedó bloqueado en 10.A.2.

Durante 10.A.3 hubo conexión y reconexión cliente-servidor en los perfiles examinados. La GUI de FTB Teams y el aviso territorial CMI se observaron en C y D antes del reinicio. La persistencia de un archivo de equipo se verificó en disco para D. La GUI post-reinicio, la comprobación funcional de los handlers Air War, el rechazo con una segunda cuenta autenticada, la parada normal de A/C y el aislamiento de egreso quedaron pendientes. El Director cerró 10.A.3 con GO condicionado y reservó esas pruebas para el candidato final.

Esta evidencia no acredita el JAR 0.2.0-RC1, que incluye la integración estática de Warnautics posterior. Las verificaciones completas de cliente, servidor, ausencia/presencia de opcionales, persistencia e interfaces quedan para QA del candidato final. No se han realizado como parte de esta preparación.

## Dependencias y configuración

Las trece dependencias obligatorias permanecen fijadas por nombre y SHA-256. El directorio local actual de mods de servidor de KxCraft coincidió en bytes con los trece hashes. El Packwiz client local continúa marcado como reconciliación privada y no instalable. Esa comparación no certifica una publicación Packwiz ni identifica un commit Git de KxCraft.

Warnautics CE 1.2.1 aparece como integración opcional cbc_more_content. No forma parte de las trece dependencias obligatorias ni se empaqueta en CMI. Project: Explosive y Air War también permanecen opcionales en sus respectivos contratos.

La preparación RC1 no modifica configuración instalada. MineColonies conserva sus valores actuales.

## Evidencia por ciclo

- [10.B — Warnautics CE](docs/cmi-0.2.0/CYCLE-10B-WARNAUTICS-INTEGRATION.md)
- [10.A.3 — runtime asistido](docs/cmi-0.2.0/CYCLE-10A.3-ASSISTED-CLIENT-SERVER-VALIDATION.md)
- [09.C — seguridad territorial y Sable](docs/cmi-0.2.0/CYCLE-09C-TERRITORIAL-SAFETY-AND-CLOSURE.md)
- [09.C.2 — lanzamientos Warnautics montados](docs/cmi-0.2.0/CYCLE-09C.2-SABLE-MOUNTED-WEAPON-ACTUATION.md)
- [09.C.2.1 — consistencia de lanzamientos](docs/cmi-0.2.0/CYCLE-09C.2.1-WARNAUTICS-LAUNCH-CONSISTENCY.md)
- [09.C.3 — Radar Spear y CIWS montados](docs/cmi-0.2.0/CYCLE-09C.3-MOUNTED-RADAR-CONSISTENCY.md)
- [MineColonies territorial](docs/cmi-0.2.0/MINECOLONIES-TERRITORIAL-INTEGRATION.md)

Los informes por ciclo preservan sus propias matrices de pruebas. Las comprobaciones estáticas, deterministas y de bytecode no se describen aquí como pruebas jugables.

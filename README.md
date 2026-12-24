# Create Military Integration 0.2.0-RC1

CMI integra controles administrativos, diplomacia y protecciones territoriales con los sistemas originales del perfil objetivo de Minecraft 1.21.1 y NeoForge 21.1.265.

**Estado:** candidato estático para revisión de Sol. No es una autorización de instalación ni un lanzamiento final. La matriz actual de funcionalidades, bloqueos y deuda runtime está en [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md). El contraste de dependencias y la identidad del artefacto están en [el informe RC1](docs/cmi-0.2.0/RELEASE-CANDIDATE-0.2.0-RC1.md).

## Alcance actual

- La configuración contextual se valida en el servidor y usa propiedad acreditada de componentes terrestres. Sable Cleanup sigue siendo la única autoridad de propiedad de subniveles Sable.
- FTB Teams es la autoridad diplomática de CMI. MineColonies se integra por sus registros territoriales nativos y conserva sus configuraciones actuales.
- Las protecciones localizadas de CBC, Warium CE, Project: Explosive, Air War y Warnautics reutilizan los contratos existentes de CMI. Sus límites y las operaciones no cubiertas están documentados por integración.
- CMI no registra comandos propios de configuración. Las interfaces nativas existentes se conservan.

La existencia de una integración estática no acredita por sí misma que una función sea jugable. CIWS y Radar Spear sobre Sable, la neutralización ampliada de Aim-9 y la propiedad CMI de DropBomb siguen bloqueadas o pendientes según sus contratos.

## Compilar

Requiere JDK 21 y los JAR externos exactos del perfil que se quiera verificar. Los originales se leen desde sus directorios y no se empaquetan en CMI.

    $mods = 'RUTA_AL_DIRECTORIO_DE_MODS'
    .\gradlew.bat --gradle-user-home .gradle-home "-PmodpackDir=$mods" "-PcandidatesDir=$mods" --offline verifyDependencies jar

El artefacto candidato se genera en build/libs/create-military-integration-0.2.0-RC1.jar, junto al JAR de fuentes. El build no instala el archivo ni inicia Minecraft.

Las trece dependencias obligatorias están fijadas en [dependency-hashes.properties](dependency-hashes.properties). Warnautics CE 1.2.1, Project: Explosive y Air War continúan siendo dependencias opcionales cuando corresponde a cada integración.

## Informes de integración

Los informes de ciclo conservan la evidencia detallada. [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) reúne el estado vigente sin reemplazar esas fuentes.

- [MineColonies territorial](docs/cmi-0.2.0/MINECOLONIES-TERRITORIAL-INTEGRATION.md)
- [Warnautics CE 1.2.1](docs/cmi-0.2.0/CYCLE-10B-WARNAUTICS-INTEGRATION.md)
- [Seguridad territorial y Sable](docs/cmi-0.2.0/CYCLE-09C-TERRITORIAL-SAFETY-AND-CLOSURE.md)
- [Radar y sistemas montados sobre Sable](docs/cmi-0.2.0/CYCLE-09C.3-MOUNTED-RADAR-CONSISTENCY.md)
- [Validación runtime asistida](docs/cmi-0.2.0/CYCLE-10A.3-ASSISTED-CLIENT-SERVER-VALIDATION.md)

CMI no contiene fuentes decompiladas ni empaqueta JAR de terceros. Consulta [THIRD_PARTY.md](THIRD_PARTY.md).

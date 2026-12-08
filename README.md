# Create Military Integration

Complemento experimental para Minecraft 1.21.1 / NeoForge **21.1.265**, con las versiones locales fijadas en `dependency-hashes.properties`.

**No es una integración militar completa ni una versión lista para el servidor habitual.** Se ha compilado y revisado estáticamente; no se ha iniciado Minecraft para comprobar mixins o comportamiento. El detalle funcional está en [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md).

## Compilar

Requiere un JDK 21. Los originales se leen desde sus directorios y nunca se empaquetan en el complemento.

```powershell
.\gradlew.bat --gradle-user-home .gradle-home `
  -PmodpackDir="RUTA_AL_PERFIL/mods" `
  -PcandidatesDir="RUTA_A/_descompiled/mods" build
```

Los candidatos externos deben llamarse `create_radar-5.1.3-1.21.1.jar`, `create-better-targeting-1.0.0.1.jar` y `Sable_Cleanup_0.4.0.jar`; se verifica su contenido por SHA-256, no solo por nombre. Las dependencias de desarrollo de Minecraft/NeoForge se descargan en la caché del proyecto. Los comandos de ejecución del juego están bloqueados por el build.

Salida: `build/libs/create-military-integration-0.1.0-dev.jar`, junto al JAR de fuentes. Ninguna tarea instala esos archivos en el modpack.

## Política del servidor

Los blancos desconocidos y neutrales se rechazan. Una relación hostil explícita nunca invalida una relación aliada acreditada. Se protegen ciudadanos MineColonies, todas las zonas reconocidas como colonia y reclamaciones FTB amigas de manera conservadora. Esto puede impedir disparos desde o a través de esas zonas: no equivale a un sistema flexible de reglas de guerra.

La raíz `/cmi` requiere `permission level 2`; no todos sus diagnósticos requieren una fuente jugador. La mayoría de los cambios de configuración vuelven a validar en servidor al jugador, componente exacto, alcance y propietario vigente. Los componentes terrestres compatibles capturan al jugador autenticado que los coloca; Sable Cleanup sigue siendo la única autoridad de propiedad de plataformas Sable. `/cmi claim` permanece transitoriamente para asignar componentes terrestres sin propietario y no permite reasignar un dueño conocido. Los comandos de configuración siguen siendo temporales y no constituyen la interfaz final para jugadores.

Las rutas actuales abarcan `claim`, `ships`, `relation`, `heat`, `interceptor`, `ciws`, `ciwsradar`, `radarspearprofile`, `radarspearradar`, `radarspearauto`, `managed` y `mounted inspect`. Su persistencia, permisos, consumidores y sustituciones nativas previstas están inventariados en [Cycle 04.A](docs/cmi-0.2.0/CYCLE-04A-NATIVE-CONFIGURATION-FOUNDATION.md).

No se alteran globalmente las unidades CIWS hostiles de Warium. La automatización de Radars necesita la autorización y el corredor verificados por CMI. Las misiones de coordenadas sin blanco identificado se rechazan.

Las relaciones entre facciones se consultan y administran desde **Diplomacia** dentro de la pantalla original de FTB Teams. Las alianzas solo se confirman cuando son recíprocas; la hostilidad es dirigida y ya no se configura mediante comandos CMI.

## Dependencias

Create 6.0.10; Aeronautics 1.3.2; Sable 2.0.6; Sable Cleanup 0.4.0; CBC 5.11.7; CBC Neo Warfare 0.0.6v; CBC Warium Projectiles 1.2.0; Warium CE 1.0.4; Create Radars 5.1.3-1.21.1; Better Targeting 1.0.0.1. FTB Teams/Chunks y MineColonies corresponden al perfil auditado. No requiere Simulated Missiles ni Create Aero Radars.

## Código externo

No contiene fuentes decompiladas ni JAR de los mods originales. El código de integración usa firmas e interfaces de las versiones existentes. Consulta [THIRD_PARTY.md](THIRD_PARTY.md).

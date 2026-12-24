# CMI 0.2.0-RC1 — preparación de candidato

## Estado

Artefacto preparado para revisión de Sol. Este commit actualiza metadatos de versión y documentación. No añade código de producción ni autoriza una publicación final o instalación en KxCraft.

Baseline de preparación a8b09de9e27702d77114637275a497396dd3a231 en develop/cmi-0.2.0.

## Dependencias frente a KxCraft

Se compararon los trece archivos obligatorios de dependency-hashes.properties con el directorio local actual server/mods del perfil KxCraft. Los trece nombres estaban presentes y los trece SHA-256 coincidieron exactamente.

| Dependencia obligatoria | SHA-256 fijado y observado | Resultado |
| --- | --- | --- |
| create-1.21.1-6.0.10.jar | EF87FE5709F1BA1F5B8BB20A2925B5AFB4669E178FD6D8BF10C167759EEFE37A | MATCH |
| sable-neoforge-1.21.1-2.0.6.jar | 9C199157843BF953A47DFF625FC5BB41C01A90538D35AD18E6996BBCB8A617C2 | MATCH |
| createbigcannons-5.11.7+mc.1.21.1.jar | EA017AB94637032D039899D88404838D173FA0E6286657CAE6A6C3AF459E87CA | MATCH |
| cbcmodernwarfare-0.0.6v+mc.1.21.1-neoforge.jar | F8BBFCB4766F08A88C773A60AA154C4EB9704F974266E00F00569C765667A348 | MATCH |
| cbcwariumce-1.2.0.jar | A1A6D1F972F61E2CD5BD1A78AA19A858964F9A26E97A238962552073921DE85B | MATCH |
| wariumce-1.0.4.jar | AA0DD2FA8B5C8C2B4FFF40B4FE2189D94BC9D07240F43A5E6AF95D109B39E27E | MATCH |
| create_radar-5.1.3-1.21.1.jar | F06300FE8A5E663720F38944094B2F367D6912E15A4E1C6C0DAF4369CB6D2C25 | MATCH |
| create-better-targeting-1.0.0.1.jar | D31DCB676ADE66D47F8165001DE339DF195C9BB5B8E8A31877A246A91F70EF55 | MATCH |
| Sable_Cleanup_0.4.0.jar | 3FDA7E5BC60FD6123025AEBBAD342A82A57789373073F5C848D7649BA4A56964 | MATCH |
| ftb-teams-neoforge-2101.1.11.jar | E6BCD670493624E6906DF872A9C6AF4A33FE6405CAC57A32C59CD4CD5838C655 | MATCH |
| ftb-chunks-neoforge-2101.1.22.jar | 4BA1B3352184FA7F6E2AA4BCA76EDD074867697D62344DFA50DCCCDB4DAB5217 | MATCH |
| minecolonies-1.1.1403-1.21.1.jar | C8D4373FFC8A76638C8EDF2BB6716F9209599032209C48D0D559B787F69A0561 | MATCH |
| more_missiles-1.1.0-NEOFORGE.jar | F4D8F60C09F7F51910F024B33A25A71BBBAA35B3EDBCCF5D4B81E45C7A987FE9 | MATCH |

| Artefacto opcional | Mod ID esperado | SHA-256 local observado | Resultado |
| --- | --- | --- | --- |
| Create_Warnautics-1.2.1-mc.1.21.1.jar | cbc_more_content, versión 1.2.1 | 99534470A8FD5AAA6E5465C73746D44485D3A0D493186EA5C4DAA3366B11DE19 | Coincide con el contrato opcional de neoforge.mods.toml |

La carpeta raíz KxCraft observada no expone metadatos Git, por lo que no se atribuye esta comparación a un SHA de commit de KxCraft. El packwiz-client/pack.toml local indica 1.0.0-reconciliation-hold y PACKWIZ-CLIENT-DRAFT-STATUS.json lo clasifica como privado, no instalable y no distribuible. No se considera una publicación aprobada. La verificación de bytes del perfil de servidor no cambia ese estado.

Warnautics, Project: Explosive y Air War no se añadieron a dependency-hashes.properties como dependencias obligatorias. CMI no empaqueta sus JAR ni clases.

## Versionado y artefacto

build.gradle y META-INF/neoforge.mods.toml declaran 0.2.0-RC1. El archivo producido es build/libs/create-military-integration-0.2.0-RC1.jar.

| Dato | Resultado |
| --- | --- |
| Tamaño | 818.154 bytes |
| SHA-256 | 0CAAFA59831AB50DED58D458FCF4662EC00F79B0FE64F0DAC7DCF1EF7EBAC352 |

## Verificación de esta preparación

| Comprobación | Estado |
| --- | --- |
| SHA-256 de las trece dependencias frente al perfil local KxCraft | PASS |
| Identidad opcional de Warnautics CE 1.2.1 | PASS |
| verifyDependencies --offline contra los JAR de server/mods | PASS |
| Compilación y generación del JAR RC1 | PASS |
| git diff --check | PASS |
| Suites generales | No repetidas, conforme al alcance |
| Pruebas runtime del artefacto RC1 | No ejecutadas |

Gradle intentó primero resolver el plugin NeoForge 2.0.148 desde un Gradle home local sin esa caché y la ejecución offline se detuvo antes de compilar. Se repitió con la caché Gradle ya existente del usuario, conservando modo offline. La verificación de hashes y la generación del JAR finalizaron correctamente.

## Límite de aceptación

El informe consolidado [IMPLEMENTATION_STATUS.md](../../IMPLEMENTATION_STATUS.md) distingue implementación estática, evidencia runtime anterior, deuda de QA y sistemas bloqueados. El GO condicionado de 10.A.3 no representa una aprobación funcional del candidato RC1. Las pruebas finales de cliente/servidor y las interacciones de Warnautics permanecen para QA del candidato final.

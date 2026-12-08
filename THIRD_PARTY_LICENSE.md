# Avisos de licencias de terceros

Chess Intelligence Platform (CIP) utiliza software y componentes de terceros. Cada componente conserva sus propios derechos de autor y condiciones de licencia. La licencia MIT de CIP no sustituye ni modifica esas licencias.

Este documento registra las dependencias directas y los componentes de infraestructura identificados a partir de los manifiestos y Dockerfiles de la configuración actual del proyecto. **No es un inventario exhaustivo de dependencias transitivas ni de todos los paquetes del sistema operativo incluidos en las imágenes Docker.**

## 1. Backend: dependencias Java

| Componente | Versión declarada o gestionada | Licencia |
|---|---:|---|
| Spring Boot y sus starters | 4.2.0 | Apache-2.0 |
| Flyway (`flyway-core`, `flyway-database-postgresql`) | 12.11.0, gestionada por Spring Boot 4.2.0 | Apache-2.0 |
| Chesslib | 1.3.7 | Apache-2.0 |
| Java-FSRS (`io.github.open-spaced-repetition:fsrs`) | 1.0.0 | MIT |
| PostgreSQL JDBC Driver | Versión gestionada por Spring Boot 4.2.0 | BSD-2-Clause |
| Testcontainers y módulos de pruebas | Versiones gestionadas por Spring Boot 4.2.0 | Apache-2.0 |

Referencias de licencias y proyectos:

- Spring Boot: https://github.com/spring-projects/spring-boot
- Flyway: https://github.com/flyway/flyway
- Chesslib: https://github.com/bhlangonijr/chesslib
- Java-FSRS: https://github.com/open-spaced-repetition/java-fsrs
- PostgreSQL JDBC Driver: https://jdbc.postgresql.org/license/
- Testcontainers: https://github.com/testcontainers/testcontainers-java

## 2. Frontend: dependencias npm

Las versiones siguientes son los rangos escritos en `frontend/package.json`, no versiones resueltas de un archivo de bloqueo. En la versión revisada no se ha proporcionado ni se encuentra `pnpm-lock.yaml`; por ello, no se afirma que estos rangos identifiquen una instalación exacta.

| Paquete | Versión declarada en `package.json` | Licencia |
|---|---:|---|
| React | `^19.3.1` | MIT |
| React DOM | `^19.3.1` | MIT |
| react-chessboard | `^5.12.4` | MIT |
| chess.js | `^1.4.0` | BSD-2-Clause |
| Vite | `^8.4.1` | MIT |
| `@vitejs/plugin-react` | `^6.3.0` | MIT |
| Tailwind CSS | `^4.2.2` | MIT |
| `@tailwindcss/vite` | `^4.2.2` | MIT |
| TypeScript | `~7.0.2` | Apache-2.0 |
| `@types/react` | `^19.2.0` | MIT |
| `@types/react-dom` | `^19.2.0` | MIT |

Referencias:

- React y React DOM: https://github.com/facebook/react
- react-chessboard: https://github.com/Clariity/react-chessboard
- chess.js: https://github.com/jhlywa/chess.js
- Vite: https://github.com/vitejs/vite
- Vite React plugin: https://github.com/vitejs/vite-plugin-react
- Tailwind CSS: https://github.com/tailwindlabs/tailwindcss
- TypeScript: https://github.com/microsoft/TypeScript
- DefinitelyTyped: https://github.com/DefinitelyTyped/DefinitelyTyped

## 3. Stockfish 19 incluido en la imagen del backend

CIP descarga e incluye el ejecutable oficial de Stockfish 19 en la imagen Docker del backend. El motor se inicia como un proceso externo y se comunica con la aplicación mediante el protocolo UCI; no se enlaza como biblioteca dentro de la JVM.

- Proyecto oficial: https://github.com/official-stockfish/Stockfish
- Versión: Stockfish 19.
- Etiqueta de código fuente: `sf_19`.
- Commit asociado a la etiqueta: `edb0d9d`.
- Código fuente: https://github.com/official-stockfish/Stockfish/tree/sf_19
- Publicación oficial: https://github.com/official-stockfish/Stockfish/releases/tag/sf_19
- Licencia: GNU General Public License, versión 3 (GPL-3.0).
- Texto de licencia incorporado en la imagen: `/usr/share/licenses/stockfish/COPYING.txt`.

Stockfish exige que, cuando se redistribuye el programa, se proporcione la licencia y el código fuente completo correspondiente al binario o una referencia desde la que pueda obtenerse el código fuente necesario para generar ese binario. La referencia anterior identifica la etiqueta fuente oficial utilizada por esta integración. Si en el futuro se modifica Stockfish, también deberán publicarse los cambios bajo GPL-3.0.

La documentación oficial de Stockfish explica que puede distribuirse junto a otro sistema bajo licencias distintas cuando ambos programas se mantienen como programas independientes y se comunican a distancia, sin quedar combinados como un único programa. El uso de un proceso externo y UCI en CIP sigue ese diseño técnico; esta descripción no constituye una opinión legal sobre cualquier forma futura de empaquetado o integración.

La licencia MIT de CIP **no cubre Stockfish** ni convierte su licencia GPL-3.0 en MIT.

## 4. Imágenes Docker y componentes del sistema

Los Dockerfiles y `docker-compose.yml` identifican, entre otros, estos componentes:

| Componente | Uso en CIP | Licencia del proyecto/componente principal |
|---|---|---|
| Eclipse Temurin 21 JRE | Imagen final del backend | GPL-2.0 con Classpath Exception (más avisos de componentes incluidos) |
| Nginx | Servidor de la imagen final del frontend | BSD-2-Clause |
| PostgreSQL | Servicio de base de datos (`postgres:18-alpine`) | PostgreSQL License |
| Alpine Linux y paquetes del sistema | Base de imágenes Alpine y utilidades de sistema | Licencias diversas, según cada paquete |

Las etapas `build` basadas en `maven:3.9.9-eclipse-temurin-21` y `node:24-alpine` son etapas de construcción de Docker multi-stage; no se copian como imágenes base completas a las etapas finales. Las imágenes finales sí incorporan sus respectivas bases de ejecución, aplicaciones y paquetes indicados por cada Dockerfile.

Las licencias de los paquetes del sistema incluidos en Alpine y los avisos de las imágenes base deben consultarse en los avisos y metadatos publicados por sus respectivos proyectos. Esta tabla no reemplaza ese inventario por paquete.

Referencias:

- Eclipse Temurin: https://adoptium.net/docs/faq/
- Nginx: https://github.com/nginx/nginx
- PostgreSQL: https://www.postgresql.org/about/licence/
- Node.js: https://github.com/nodejs/node/blob/main/LICENSE

## 5. Dependencias transitivas y alcance del inventario

Maven y pnpm pueden incorporar dependencias transitivas que no aparecen como dependencias directas en los manifiestos. Cada una conserva su propia licencia y sus avisos.

No se presenta este archivo como una lista completa de todas las dependencias transitivas. Para mantenerlo exacto, cualquier inventario futuro deberá generarse a partir de las dependencias realmente resueltas y de las imágenes concretas que se distribuyan. La ausencia de una dependencia en esta tabla no significa que carezca de licencia ni que esté cubierta por la MIT de CIP.

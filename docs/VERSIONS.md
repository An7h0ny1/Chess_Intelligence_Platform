# Componentes y versiones declaradas — Chess Intelligence Platform

**Fecha de revisión:** 2026-12-08  
**Alcance:** manifiestos y Dockerfiles de la configuración actual del proyecto.

Este documento distingue entre versiones declaradas en los manifiestos y etiquetas Docker. No todas las referencias fijan una versión exacta: los rangos semver de `package.json` permiten actualizaciones dentro del rango y algunas etiquetas Docker (`alpine`, `21-jre`, etc.) pueden apuntar a nuevas revisiones.

## Backend y base de datos

| Componente | Versión o referencia declarada | Licencia principal | Observaciones |
|---|---|---|---|
| Java | 21 (`java.version`) | Depende de la distribución; Eclipse Temurin usa GPL-2.0 con Classpath Exception | La versión mayor está fijada; la etiqueta de imagen no fija el parche de la JVM. |
| Spring Boot | 4.2.0 | Apache-2.0 | Versión fijada en el parent de Maven. Publicación GA: 19 nov 2026. |
| Flyway | 12.11.0 | Apache-2.0 | Versión gestionada por Spring Boot 4.2.0. |
| PostgreSQL | `postgres:18-alpine` | PostgreSQL License | Fija la rama mayor 18, no el parche exacto; la etiqueta puede avanzar dentro de esa rama. |
| Chesslib | 1.3.7 | Apache-2.0 | Versión declarada explícitamente en `pom.xml`. |
| Java-FSRS | 1.0.0 | MIT | Versión declarada explícitamente en `pom.xml`. |
| PostgreSQL JDBC Driver | Gestionada por Spring Boot 4.2.0 | BSD-2-Clause | La versión no está escrita directamente en `pom.xml`. |
| Testcontainers | Gestionada por Spring Boot 4.2.0 | Apache-2.0 | La versión no está escrita directamente en `pom.xml`. |
| Stockfish | 19 (`sf_19`) | GPL-3.0 | Descarga del binario Linux universal x86-64 desde la publicación oficial. |

## Frontend

Los siguientes valores proceden de `frontend/package.json`:

| Componente | Rango declarado | Licencia principal |
|---|---:|---|
| React | `^19.3.1` | MIT |
| React DOM | `^19.3.1` | MIT |
| react-chessboard | `^5.12.4` | MIT |
| chess.js | `^1.4.0` | BSD-2-Clause |
| TypeScript | `~7.0.2` | Apache-2.0 |
| Vite | `^8.4.1` | MIT |
| `@vitejs/plugin-react` | `^6.3.0` | MIT |
| Tailwind CSS | `^4.2.2` | MIT |
| `@tailwindcss/vite` | `^4.2.2` | MIT |
| `@types/react` | `^19.2.0` | MIT |
| `@types/react-dom` | `^19.2.0` | MIT |
| `@xyflow/react` | `13.0.3` | MIT | 

### Interpretación de los rangos

- `^` permite instalar versiones compatibles dentro del mismo rango mayor de acuerdo con semver.
- `~` permite actualizaciones de parche dentro de la misma línea menor.
- No hay `pnpm-lock.yaml` en el frontend en esta revisión. Por tanto, no se documenta aquí un conjunto exacto de versiones npm resueltas.

## Imágenes Docker declaradas

| Etapa/servicio | Imagen o referencia | Observaciones |
|---|---|---|
| Backend, construcción | `maven:3.9.9-eclipse-temurin-21` | Etapa `build` multi-stage; no se copia como imagen completa a la etapa final. |
| Backend, ejecución | `eclipse-temurin:21-jre` | Imagen final; el parche exacto de Temurin no queda fijado por esta etiqueta. |
| Frontend, construcción | `node:24-alpine` | Etapa `build` multi-stage; no se copia como imagen completa a la etapa final. |
| Instalación de pnpm | `ghcr.io/pnpm/pnpm:12-alpine` | La etiqueta fija la línea principal 12, no una revisión concreta. |
| Frontend, ejecución | `nginx:1.27-alpine` | Imagen final Nginx sobre Alpine; la etiqueta no fija el parche exacto de Nginx ni de Alpine. |
| Base de datos | `postgres:18-alpine` | Imagen de PostgreSQL sobre Alpine; no fija el parche de PostgreSQL. |

## Notas sobre Spring Boot 4.2.0

El `pom.xml` utiliza los starters modulares de Spring Boot 4, incluyendo `spring-boot-starter-webmvc` y `spring-boot-starter-flyway`, junto con sus módulos de prueba correspondientes. Spring Boot 4 utiliza Jackson 3 en su línea principal.

## Reproducibilidad

Las versiones exactas de las dependencias transitivas Java y npm dependen de la resolución de Maven y pnpm. Este documento no pretende sustituir un lockfile ni un inventario completo de dependencias. Las imágenes Docker indicadas por etiquetas no fijadas a digest también pueden cambiar con el tiempo.

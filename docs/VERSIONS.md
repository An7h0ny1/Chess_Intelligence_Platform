# Versiones Fijadas — Chess Intelligence Platform (Fase 1)

| Componente | Versión fijada | Licencia | Fuente / Notas |
| :--- | :--- | :--- | :--- |
| **Java** | `21` (LTS) | GPLv2+CE | JDK ya validado en entorno local |
| **Spring Boot** | `4.2.0` | Apache 2.0 | Release GA (19 nov 2026) en start.spring.io |
| **PostgreSQL** | `18.7` (`postgres:18-alpine`) | PostgreSQL | Rama estable (12 nov 2026); se evita 19.0 recién salida |
| **Chesslib** | `1.3.7` | Apache 2.0 | JitPack (`com.github.bhlangonijr:chesslib`) |
| **Java-FSRS** | `1.0.0` | MIT | Maven Central (`io.github.open-spaced-repetition:fsrs`) |
| **Stockfish** | `19` (Universal x86-64) | GPL-3.0 | Release oficial (5 sep 2026); `.exe` en Windows y binario Linux en Docker |
| **React** | `19.3.1` | MIT | Última estable en npm (14 oct 2026) |
| **TypeScript** | `7.0.2` | Apache 2.0 | Última estable en npm (7.1 está en RC) |
| **Vite** | `8.4.1` | MIT | Última estable en npm (1 dic 2026; incluye parches de seguridad recientes) |
| **react-chessboard** | `5.12.4` | MIT | Última estable en npm (22 nov 2026) |
| **chess.js** | `1.4.0` | BSD-2-Clause | Validada para reglas rápidas en cliente |

## Notas importantes de Spring Boot 4.2.0
* Spring Boot 4 modularizó los starters: **Spring Web** genera `spring-boot-starter-webmvc` (y `spring-boot-starter-webmvc-test`), **Flyway** requiere `spring-boot-starter-flyway`, y el mapeo JSON usa **Jackson 3** (`tools.jackson.*`).
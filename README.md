# Chess Intelligence Platform (CIP)

Entrenador de ajedrez que conecta tu repertorio con tus **partidas reales**: detecta dónde te saliste de la teoría, mide el costo con **Stockfish 19** y pone esa posición al frente de tu cola de **repetición espaciada (FSRS-5)**.

> **Estado:** Fase 1 de 5 — *Partida real → Desviación Stockfish → Tarjeta FSRS-5 → Práctica*

## 🎬 Demostración

https://github.com/user-attachments/assets/07130e3a-91bf-4d9c-92b2-3d04b9bb1fb2

## El ciclo cerrado

1. **Importar:** pegas una partida en PGN e indicas tu bando.
2. **Diagnosticar:** se confronta cada jugada con el grafo del repertorio mediante claves canónicas de posición (transposiciones y *en passant* normalizado). En tu **primera desviación**, Stockfish evalúa la posición antes y después.
3. **Adaptar:** si la pérdida es de 30 centipawns o más (o reincides en una alternativa de libro), la posición sube a tu cola marcada como **Origen: Partida**.
4. **Entrenar:** respondes en el tablero (validación inmediata con `chess.js`, confirmación autoritativa en servidor con Chesslib) y FSRS-5 programa el siguiente repaso.

## Alcance de esta versión (Fase 1)

| Incluye | Todavía no incluye |
|---|---|
| Un repertorio de Blancas (~30 posiciones) | Cursos y lecciones |
| Importar una partida por vez | Importar varias partidas a la vez |
| Primera desviación y evaluación con Stockfish | Análisis de errores fuera del repertorio |
| Tarjetas FSRS-5 y Arena de práctica | Pilares de progreso, registro y login |
| Usuario demo único | Explicaciones con IA |

## Hoja de ruta

- **Fase 2 — Núcleo ajedrecístico:** robustecer el grafo del repertorio, transposiciones y lectura de variantes y comentarios PGN.
- **Fase 3 — Currículum y entrenamiento:** incorporar cursos, lecciones y ejercicios conectados con la práctica espaciada.
- **Fase 4 — Aplicación multiusuario:** cuentas, inscripciones, análisis asíncrono y gestión de instancias de Stockfish.
- **Fase 5 — Cierre del producto:** IA local opcional, pruebas E2E, documentación y demo final.

## Probar la demo

1. Levanta el proyecto (abajo) y abre http://localhost/.
2. En **Laboratorio**, pega la partida de ejemplo y elige Blancas.
3. Revisa la desviación detectada y pulsa **Practicar esta posición ahora**.

## Stack

| Capa | Tecnología |
|---|---|
| Backend | Java 21 + Spring Boot 4.2.0 (paquetes `chess`, `repertoire`, `training`, `analysis`) |
| Datos | PostgreSQL + Flyway |
| Reglas y PGN | Chesslib |
| Repetición espaciada | Java-FSRS (FSRS-5) |
| Motor | Stockfish 19, proceso externo vía UCI |
| Frontend | React 19 + TypeScript 7 + Vite 8, `react-chessboard`, `chess.js` |
| Infraestructura | Docker Compose |

Las versiones declaradas y las etiquetas de imágenes Docker están descritas en [`VERSIONS.md`](VERSIONS.md).

## Arranque en 1 comando

Requisitos: Docker Engine y Docker Compose; puertos `80`, `5432` y `8080` disponibles.

```bash
git clone <URL_DEL_REPOSITORIO>
docker compose up -d --build
```

Abre http://localhost/. Para reiniciar con datos limpios: `docker compose down -v`.

> **Seguridad:** esta versión está pensada para ejecución local y no incluye autenticación. No la expongas directamente a internet. Las credenciales definidas en `docker-compose.yml` son únicamente de desarrollo local y deben sustituirse antes de cualquier despliegue.

## Licencias y derechos

- **Código de software propio de CIP:** MIT, con el alcance y las exclusiones descritos en [`LICENSE`](LICENSE).
- **Contenido original reservado:** [`CONTENT-RIGHTS.md`](CONTENT-RIGHTS.md) explica el tratamiento de los materiales pedagógicos originales que puedan añadirse en fases posteriores. La Fase 1 actual no incluye cursos ni lecciones.
- **Componentes de terceros:** conservan sus licencias propias. Los avisos conocidos se documentan en [`THIRD_PARTY_LICENSE.md`](THIRD_PARTY_LICENSE.md).
- **Stockfish 19:** se distribuye bajo GPL-3.0 y se incluye como proceso externo en la imagen Docker del backend. El aviso identifica la licencia y la referencia al código fuente de la etiqueta `sf_19`.

La licencia MIT de CIP no sustituye ni modifica las licencias de las dependencias o herramientas de terceros.

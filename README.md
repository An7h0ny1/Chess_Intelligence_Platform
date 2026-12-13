# Chess Intelligence Platform (CIP)

Entrenador de ajedrez que conecta tu repertorio con tus **partidas reales**: construye y explora tu árbol de aperturas con detección de transposiciones, identifica dónde te saliste de la teoría al jugar, mide el costo con **Stockfish 19** y prioriza automáticamente esa posición en tu cola de **repetición espaciada (FSRS-5)**.

> **Estado:** Versión funcional local-first — *Grafo PGN + Transposiciones → Partida real → Diagnóstico Stockfish → Remediación FSRS-5 → Arena*

## 🎬 Demostración

https://github.com/user-attachments/assets/07130e3a-91bf-4d9c-92b2-3d04b9bb1fb2

https://github.com/user-attachments/assets/c0a49e2a-def1-4dd6-b1a8-6d3417e9de21





## El ciclo cerrado

1. **Construir e importar:** creas repertorios de Blancas o Negras desde archivos PGN con variantes anidadas, comentarios y trampas, o editando jugadas directamente sobre el tablero.
2. **Diagnosticar:** pegas una partida real en PGN e indicas tu bando (y opcionalmente el repertorio). El sistema confronta cada jugada con el grafo mediante claves canónicas de posición (soportando transposiciones y *en passant* normalizado). En tu **primera desviación**, Stockfish evalúa la posición antes y después.
3. **Adaptar:** si la pérdida es de 0.30 peones (30 centipawns) o más —o reincides en una alternativa de libro—, la posición sube al frente de tu cola marcada como **Origen: Partida**.
4. **Entrenar:** respondes en la Arena (validación inmediata en cliente con `chess.js`, confirmación autoritativa en servidor con Chesslib), recibes feedback clasificado en 4 niveles y FSRS-5 programa el siguiente repaso.

## Funcionalidades disponibles

| Funcionalidad | Disponibilidad |
|---|---|
| Repertorios de Blancas y Negras (personales y demo *Londres mini*) | Implementada |
| Importador PGN de repertorios con variantes anidadas, comentarios y NAGs (`MERGE` / `REPLACE`) | Implementada |
| Explorador visual de grafo con detección de transposiciones y prevención de ciclos | Implementada |
| Editor interactivo de jugadas en tablero (roles *Principal*, *Alternativa*, *Trampa* y archivado) | Implementada |
| Importación de partidas reales PGN y detección de primera desviación | Implementada |
| Evaluación de posiciones con Stockfish 19 y remediación automática | Implementada |
| Arena de práctica con 4 niveles de feedback, alternativas de motor (`ENGINE_EQUAL`) y FSRS-5 | Implementada |
| Usuario demo único | Implementado |

## Probar la demo

1. Levanta el proyecto (abajo) y abre http://localhost/.
2. En **Laboratorio de Partidas**, carga el ejemplo con error táctico, elige Blancas, pulsa **Analizar partida** y haz clic en **Practicar esta posición ahora →**.
3. En **Repertorios y Grafo**, explora el mapa de variantes de **Londres mini**, haz clic en un nodo marcado con **`⇄ Transp.`** para ver las rutas que convergen a la misma posición, o crea un repertorio de Negras e importa un PGN en la pestaña **Importar PGN**.
4. En **Arena de Práctica**, responde sobre el tablero y prueba cómo FSRS-5 adapta el intervalo según tu respuesta (y la opción de añadir una jugada sólida fuera de libro como alternativa).

## Stack

| Capa | Tecnología |
|---|---|
| Backend | Java 21 + Spring Boot 4.2.0 (paquetes `chess`, `repertoire`, `training`, `analysis`, `identity`) |
| Datos | PostgreSQL 18.7 + Flyway |
| Reglas y PGN | Chesslib 1.3.7 (validación autoritativa) + parser PGN recursivo propio (`PgnTreeReader`) |
| Repetición espaciada | Java-FSRS 1.0.0 (FSRS-5) |
| Motor | Stockfish 19, proceso externo vía UCI |
| Frontend | React 19 + TypeScript 7 + Vite 8 + Tailwind CSS 4, `@xyflow/react`, `react-chessboard`, `chess.js` |
| Infraestructura | Docker Compose |

Las versiones declaradas y las etiquetas de imágenes Docker están descritas en [`VERSIONS.md`](VERSIONS.md).

## Arranque en 1 comando

Requisitos: Docker Engine y Docker Compose; puertos `80`, `5432` y `8080` disponibles.

```bash
git clone https://github.com/An7h0ny1/Chess_Intelligence_Platform.git
docker compose up -d --build
```

Abre http://localhost/. Para reiniciar con datos limpios: `docker compose down -v`.

> **Seguridad:** esta versión está pensada para ejecución local y no incluye autenticación. No la expongas directamente a internet. Las credenciales definidas en `docker-compose.yml` son únicamente de desarrollo local y deben sustituirse antes de cualquier despliegue.

## Licencias y derechos

- **Código de software propio de CIP:** MIT, con el alcance y las exclusiones descritos en [`LICENSE`](LICENSE).
- **Contenido original reservado:** [`CONTENT-RIGHTS.md`](CONTENT-RIGHTS.md) explica el tratamiento de los materiales pedagógicos originales que puedan incorporarse al proyecto. La versión publicada actualmente no incluye cursos ni lecciones.
- **Componentes de terceros:** conservan sus licencias propias. Los avisos conocidos se documentan en [`THIRD_PARTY_LICENSE.md`](THIRD_PARTY_LICENSE.md).
- **Stockfish 19:** se distribuye bajo GPL-3.0 y se incluye como proceso externo en la imagen Docker del backend. El aviso identifica la licencia y la referencia al código fuente de la etiqueta `sf_19`.

La licencia MIT de CIP no sustituye ni modifica las licencias de las dependencias o herramientas de terceros.

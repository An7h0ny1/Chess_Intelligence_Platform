import { useEffect, useState } from 'react';
import { Chess } from 'chess.js';
import { Chessboard } from 'react-chessboard';
import { api } from '../api';
import type {
  DeviationSeverity,
  GameDetailResponse,
  GameSummaryDto,
  PlayerSide,
  RepertoireSummary,
  SampleGameDto,
} from '../types';

interface LabViewProps {
  onPracticeCard: (cardId: string) => void;
  onDataChanged: () => Promise<void>;
}

function uciToSquares(uci: string): { startSquare: string; endSquare: string } | null {
  if (!uci || uci.length < 4) return null;
  return {
    startSquare: uci.slice(0, 2),
    endSquare: uci.slice(2, 4),
  };
}

function uciToSan(fen: string, uci: string): string {
  if (!uci || uci.length < 4) return uci;
  try {
    const chess = new Chess(fen);
    const move = chess.move({
      from: uci.slice(0, 2),
      to: uci.slice(2, 4),
      ...(uci.length > 4 ? { promotion: uci[4] } : {}),
    });
    return move ? move.san : uci;
  } catch {
    return uci;
  }
}

function formatMoveNumber(ply: number): string {
  const moveNum = Math.ceil(ply / 2);
  return ply % 2 === 1 ? `${moveNum}.` : `${moveNum}...`;
}

function formatPawns(cp: number, withPlus = true): string {
  const pawns = (cp / 100).toFixed(2);
  if (withPlus && cp > 0) return `+${pawns}`;
  return pawns;
}

function severityLabel(severity: DeviationSeverity): string {
  switch (severity) {
    case 'BOOK_ALTERNATIVE':
      return 'Alternativa sólida';
    case 'INACCURACY':
      return 'Imprecisión';
    case 'MISTAKE':
      return 'Error';
    case 'BLUNDER':
      return 'Error grave';
  }
}

function severityClasses(severity: DeviationSeverity): string {
  switch (severity) {
    case 'BLUNDER':
    case 'MISTAKE':
      return 'bg-error-container text-on-error-container border-error/40';
    case 'INACCURACY':
      return 'bg-warning-container text-on-warning-container border-warning/30';
    case 'BOOK_ALTERNATIVE':
      return 'bg-secondary-container text-on-secondary-container border-secondary/30';
  }
}

export function LabView({ onPracticeCard, onDataChanged }: LabViewProps) {
  const [pgn, setPgn] = useState('');
  const [userSide, setUserSide] = useState<PlayerSide>('WHITE');
  const [samples, setSamples] = useState<SampleGameDto[]>([]);
  const [selectedSampleId, setSelectedSampleId] = useState<string | null>(null);
  const [games, setGames] = useState<GameSummaryDto[]>([]);
  const [selectedGame, setSelectedGame] = useState<GameDetailResponse | null>(null);
  const [repertoires, setRepertoires] = useState<RepertoireSummary[]>([]);
  const [selectedRepertoireId, setSelectedRepertoireId] = useState<string>('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const loadInitial = async () => {
      try {
        const [sampleList, gameList, repertoireList] = await Promise.all([
          api.getSampleGames(),
          api.listGames(),
          api.listRepertoires(),
        ]);
        setSamples(sampleList);
        setGames(gameList);
        setRepertoires(repertoireList);
        if (sampleList.length > 0) {
          setPgn(sampleList[0].pgn);
          setUserSide(sampleList[0].userSide);
          setSelectedSampleId(sampleList[0].id);
        }
      } catch (e) {
        setError(e instanceof Error ? e.message : 'No se pudieron cargar los datos.');
      }
    };
    void loadInitial();
  }, []);

  const handleRepertoireChange = (id: string) => {
    setSelectedRepertoireId(id);
    if (!id) return;
    const found = repertoires.find((r) => r.id === id);
    if (found) {
      setUserSide(found.playerSide);
    }
  };

  const handleSideChange = (newSide: PlayerSide) => {
    setUserSide(newSide);
    // Si el repertorio seleccionado no coincide con el nuevo bando, lo limpiamos
    // para evitar que el backend lo rechace con IllegalArgumentException.
    const current = repertoires.find((r) => r.id === selectedRepertoireId);
    if (current && current.playerSide !== newSide) {
      setSelectedRepertoireId('');
    }
  };

  const handleImport = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!pgn.trim()) {
      setError('Pega una partida en formato PGN antes de analizar.');
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const result = await api.importGame(pgn, userSide, selectedRepertoireId || null);
      setSelectedGame(result);
      const updatedList = await api.listGames();
      setGames(updatedList);
      await onDataChanged();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Error al analizar la partida.');
    } finally {
      setLoading(false);
    }
  };

  const handleInspectGame = async (id: string) => {
    setError(null);
    try {
      const detail = await api.getGame(id);
      setSelectedGame(detail);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'No se pudo cargar la partida.');
    }
  };

  const deviation = selectedGame?.deviation ?? null;
  const arrows: { startSquare: string; endSquare: string; color: string }[] = [];
  const engineBestSan = deviation ? uciToSan(deviation.fenBefore, deviation.engineBestUci) : '';

  if (deviation) {
    const played = uciToSquares(deviation.playedMoveUci);
    const expected = deviation.expectedMoves[0]
      ? uciToSquares(deviation.expectedMoves[0].moveUci)
      : null;
    const engineBest = uciToSquares(deviation.engineBestUci);

    if (played) arrows.push({ ...played, color: 'rgba(239, 68, 68, 0.92)' });
    if (expected) arrows.push({ ...expected, color: 'rgba(16, 185, 129, 0.92)' });
    if (engineBest && deviation.engineBestUci !== deviation.expectedMoves[0]?.moveUci) {
      arrows.push({ ...engineBest, color: 'rgba(59, 130, 246, 0.88)' });
    }
  }

  return (
    <main className="flex-1 w-full max-w-[1280px] mx-auto px-2xl py-2xl flex flex-col gap-2xl">
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-2xl items-stretch">
        {/* Izquierda: Importar partida */}
        <section className="lg:col-span-5 flex">
          <form
            onSubmit={handleImport}
            className="w-full bg-surface-card border border-border-subtle rounded-lg p-2xl shadow-xl flex flex-col justify-between gap-lg"
          >
            <div className="flex flex-col gap-lg">
              <header className="flex flex-col gap-xs">
                <h2 className="font-headline text-headline-lg text-on-surface-card">
                  Importar partida real (PGN)
                </h2>
                <p className="font-body text-body-sm text-on-surface-muted">
                  Pega la notación de tu partida o carga un ejemplo para detectar desviaciones del repertorio.
                </p>
              </header>

              {samples.length > 0 && (
                <div className="flex flex-wrap items-center gap-sm">
                  {samples.map((s, idx) => {
                    const isSelected = selectedSampleId === s.id;
                    return (
                      <button
                        key={s.id}
                        type="button"
                        onClick={() => {
                          setPgn(s.pgn);
                          setUserSide(s.userSide);
                          setSelectedSampleId(s.id);
                          // Limpia el repertorio si entra en conflicto con el bando del ejemplo
                          const current = repertoires.find((r) => r.id === selectedRepertoireId);
                          if (current && current.playerSide !== s.userSide) {
                            setSelectedRepertoireId('');
                          }
                          setError(null);
                        }}
                        className={`inline-flex items-center gap-xs px-md py-xs rounded-sm border transition-colors duration-150 ease-out cursor-pointer ${
                          isSelected
                            ? 'bg-surface-elevated border-primary text-on-surface'
                            : 'bg-surface-input border-border-subtle text-on-surface-muted hover:text-on-surface-elevated hover:border-border-hover'
                        }`}
                      >
                        <span
                          className={`material-symbols-outlined text-body-sm ${
                            idx === 0 ? 'text-warning' : 'text-primary'
                          }`}
                          aria-hidden="true"
                        >
                          {idx === 0 ? 'bolt' : 'check_circle'}
                        </span>
                        <span className="font-label text-label-md">{s.title}</span>
                      </button>
                    );
                  })}
                </div>
              )}

              <div className="flex flex-col gap-xs">
                <label htmlFor="pgn-input" className="font-label text-label-md text-on-surface-muted">
                  Notación PGN
                </label>
                <textarea
                  id="pgn-input"
                  rows={8}
                  spellCheck={false}
                  value={pgn}
                  onChange={(e) => {
                    setPgn(e.target.value);
                    setSelectedSampleId(null);
                  }}
                  placeholder="1. d4 d5 2. Bf4 Nf6 3. e3 ..."
                  className="w-full rounded-md bg-surface-input border border-border-subtle text-on-surface-input font-mono text-mono-md p-lg focus:border-primary focus:outline-none resize-none leading-relaxed"
                />
              </div>

              {error && (
                <div className="rounded-md bg-error-container/70 border border-error/40 px-lg py-md text-body-sm text-on-error-container">
                  {error}
                </div>
              )}
            </div>

            <footer className="pt-lg border-t border-border-subtle flex flex-wrap items-center justify-between gap-md">
              <div className="flex-1 min-w-[180px]">
                <label htmlFor="repertoire-select" className="sr-only">
                  Repertorio a comparar
                </label>
                <select
                  id="repertoire-select"
                  value={selectedRepertoireId}
                  onChange={(e) => handleRepertoireChange(e.target.value)}
                  className="w-full rounded-md bg-surface-input border border-border-subtle text-on-surface-input font-label text-label-md py-sm px-md focus:border-secondary focus:outline-none"
                >
                  <option value="">Repertorio: automático (por bando)</option>
                  {repertoires.map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.name} · {r.playerSide === 'WHITE' ? 'Blancas' : 'Negras'}
                      {r.editable === false ? ' (solo lectura)' : ''}
                    </option>
                  ))}
                </select>
              </div>

              <div className="flex-1 min-w-[180px]">
                <label htmlFor="bando-select" className="sr-only">
                  Tu bando
                </label>
                <select
                  id="bando-select"
                  value={userSide}
                  onChange={(e) => handleSideChange(e.target.value as PlayerSide)}
                  className="w-full rounded-md bg-surface-input border border-border-subtle text-on-surface-input font-label text-label-md py-sm px-md focus:border-secondary focus:outline-none"
                >
                  <option value="WHITE">Tu bando: Blancas</option>
                  <option value="BLACK">Tu bando: Negras</option>
                </select>
              </div>

              <button
                type="submit"
                disabled={loading}
                className="inline-flex items-center justify-center gap-sm px-lg py-sm rounded-md bg-primary text-on-primary hover:opacity-90 disabled:opacity-50 transition-opacity duration-150 ease-out shrink-0 cursor-pointer disabled:cursor-not-allowed"
              >
                <span className="material-symbols-outlined text-body-md" aria-hidden="true">
                  analytics
                </span>
                <span className="font-label text-label-lg font-semibold">
                  {loading ? 'Analizando con Stockfish...' : 'Analizar partida'}
                </span>
              </button>
            </footer>
          </form>
        </section>

        {/* Derecha: Diagnóstico de desviación */}
        <section className="lg:col-span-7 flex">
          <article className="w-full bg-surface-card border border-border-subtle rounded-lg p-2xl shadow-xl flex flex-col gap-xl">
            <header className="flex flex-wrap items-center justify-between gap-md pb-lg border-b border-border-subtle">
              <div className="flex flex-col gap-xs">
                <h2 className="font-headline text-headline-lg text-on-surface-card">
                  Diagnóstico de desviación
                </h2>
                <p className="font-body text-body-sm text-on-surface-muted tabular-nums">
                  {selectedGame
                    ? `${selectedGame.whitePlayer} vs ${selectedGame.blackPlayer} · Resultado: ${selectedGame.result}`
                    : 'Importa una partida o selecciona una de la lista inferior'}
                </p>
              </div>

              {selectedGame?.duplicate && (
                <span className="inline-flex items-center gap-xs px-md py-xs rounded-full bg-secondary-container text-on-secondary-container border border-secondary/30">
                  <span className="material-symbols-outlined text-label-md" aria-hidden="true">
                    inventory_2
                  </span>
                  <span className="font-label text-label-sm">Ya importada</span>
                </span>
              )}
            </header>

            {!selectedGame ? (
              <div className="flex-1 flex items-center justify-center text-center py-3xl px-lg">
                <p className="font-body text-body-md text-on-surface-muted max-w-[420px]">
                  Pega una partida PGN a la izquierda y pulsa <strong>Analizar partida</strong> para confrontarla contra el repertorio y Stockfish 19.
                </p>
              </div>
            ) : !deviation ? (
              <div className="rounded-md bg-primary-container/60 border border-primary/40 px-lg py-md flex items-center gap-md">
                <span className="material-symbols-outlined text-headline-lg text-primary shrink-0" aria-hidden="true">
                  check_circle
                </span>
                <p className="font-body text-body-md text-on-primary-container">
                  No se detectó desviación tuya dentro del repertorio conocido (seguiste la teoría o el rival salió primero del libro).
                </p>
              </div>
            ) : (
              <div className="flex flex-col md:flex-row items-center md:items-start gap-xl">
                {/* Tablero */}
                <div className="flex flex-col items-center gap-md shrink-0">
                  <div
                    className="rounded-md overflow-hidden border border-border-hover shadow-lg"
                    style={{ width: '360px', maxWidth: '100%' }}
                  >
                    <Chessboard
                      options={{
                        id: 'lab-deviation-board',
                        position: deviation.fenBefore,
                        boardOrientation: selectedGame.userSide === 'BLACK' ? 'black' : 'white',
                        allowDragging: false,
                        lightSquareStyle: { backgroundColor: '#cbd5e1' },
                        darkSquareStyle: { backgroundColor: '#334155' },
                        arrows,
                      }}
                    />
                  </div>

                  <div className="flex flex-wrap items-center justify-center gap-lg pt-xs">
                    <div className="flex items-center gap-xs">
                      <span className="w-2.5 h-2.5 rounded-full bg-error shrink-0" aria-hidden="true" />
                      <span className="font-label text-label-md text-on-surface-muted">
                        Tu jugada ({deviation.playedMoveSan})
                      </span>
                    </div>
                    <div className="flex items-center gap-xs">
                      <span className="w-2.5 h-2.5 rounded-full bg-primary shrink-0" aria-hidden="true" />
                      <span className="font-label text-label-md text-on-surface-muted">
                        Repertorio ({deviation.expectedMoves.map((m) => m.moveSan).join(', ')})
                      </span>
                    </div>
                    {deviation.engineBestUci !== deviation.expectedMoves[0]?.moveUci && (
                      <div className="flex items-center gap-xs">
                        <span className="w-2.5 h-2.5 rounded-full bg-secondary shrink-0" aria-hidden="true" />
                        <span className="font-label text-label-md text-on-surface-muted">
                          Stockfish ({engineBestSan})
                        </span>
                      </div>
                    )}
                  </div>
                </div>

                {/* Métricas */}
                <div className="flex-1 w-full min-w-0 flex flex-col justify-between gap-xl self-stretch">
                  <div className="flex flex-col gap-lg">
                    <div className="flex flex-wrap items-center gap-md">
                      <span
                        className={`inline-flex items-center px-sm py-xs rounded-sm border uppercase tracking-wider ${severityClasses(
                          deviation.severity
                        )}`}
                      >
                        <span className="font-label text-label-sm">
                          {severityLabel(deviation.severity)}
                        </span>
                      </span>
                      <span
                        className="font-mono text-mono-lg text-error tabular-nums"
                        title="Un peón equivale a 1.00 de ventaja"
                      >
                        -{formatPawns(deviation.centipawnLoss, false)} peones
                      </span>
                    </div>

                    <p className="font-body text-body-md text-on-surface-card">
                      En la jugada{' '}
                      <strong className="font-mono">
                        {formatMoveNumber(deviation.plyNumber)} {deviation.playedMoveSan}
                      </strong>{' '}
                      te saliste de tu repertorio.
                    </p>

                    <div className="grid grid-cols-2 gap-md">
                      <div className="bg-surface-input border border-border-subtle rounded-md p-md flex flex-col gap-xs">
                        <span className="font-label text-label-md text-on-surface-muted">
                          Ventaja antes
                        </span>
                        <span className="font-mono text-mono-md text-primary tabular-nums">
                          {formatPawns(deviation.evalBeforeCp)} peones
                        </span>
                      </div>
                      <div className="bg-surface-input border border-border-subtle rounded-md p-md flex flex-col gap-xs">
                        <span className="font-label text-label-md text-on-surface-muted">
                          Ventaja después
                        </span>
                        <span
                          className={`font-mono text-mono-md tabular-nums ${
                            deviation.evalAfterCp < 0 ? 'text-error' : 'text-on-surface-card'
                          }`}
                        >
                          {formatPawns(deviation.evalAfterCp)} peones
                        </span>
                      </div>
                      <div className="bg-surface-input border border-border-subtle rounded-md p-md flex flex-col gap-xs">
                        <span className="font-label text-label-md text-on-surface-muted">Esperado</span>
                        <span className="font-mono text-mono-md text-primary">
                          {deviation.expectedMoves.map((m) => m.moveSan).join(' / ')}
                        </span>
                      </div>
                      <div className="bg-surface-input border border-border-subtle rounded-md p-md flex flex-col gap-xs">
                        <span className="font-label text-label-md text-on-surface-muted">
                          Mejor Stockfish
                        </span>
                        <span className="font-mono text-mono-md text-secondary">
                          {engineBestSan}
                        </span>
                      </div>
                    </div>
                  </div>

                  {deviation.remediationCardId ? (
                    <button
                      type="button"
                      onClick={() => onPracticeCard(deviation.remediationCardId!)}
                      className="w-full inline-flex items-center justify-center gap-xs px-md py-md rounded-md bg-secondary-cta text-on-secondary-cta hover:opacity-90 transition-opacity duration-150 ease-out cursor-pointer"
                    >
                      <span className="font-label text-label-md font-semibold">
                        Practicar esta posición ahora →
                      </span>
                    </button>
                  ) : (
                    <p className="font-body text-body-sm text-on-surface-muted">
                      Alternativa sólida (menos de 0.30 peones de diferencia). No requiere repaso inmediato.
                    </p>
                  )}
                </div>
              </div>
            )}
          </article>
        </section>
      </div>

      {/* Tabla inferior: Partidas importadas */}
      <section>
        <article className="bg-surface-card border border-border-subtle rounded-lg shadow-xl overflow-hidden">
          <header className="px-2xl py-lg border-b border-border-subtle flex items-center justify-between gap-md">
            <h2 className="font-headline text-headline-lg text-on-surface-card">
              Partidas importadas ({games.length})
            </h2>
          </header>

          {games.length === 0 ? (
            <p className="px-2xl py-xl font-body text-body-sm text-on-surface-muted">
              Todavía no has importado partidas.
            </p>
          ) : (
            <div className="w-full overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-border-subtle bg-surface-input/60 text-on-surface-muted">
                    <th scope="col" className="py-md px-2xl font-label text-label-md">Partida</th>
                    <th scope="col" className="py-md px-lg font-label text-label-md">Bando</th>
                    <th scope="col" className="py-md px-lg font-label text-label-md">Desviación</th>
                    <th scope="col" className="py-md px-lg font-label text-label-md">Severidad</th>
                    <th scope="col" className="py-md px-lg font-label text-label-md">Pérdida</th>
                    <th scope="col" className="py-md px-2xl text-right font-label text-label-md">Acción</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border-subtle">
                  {games.map((g) => (
                    <tr
                      key={g.id}
                      className="hover:bg-surface-elevated/40 transition-colors duration-150 ease-out"
                    >
                      <td className="py-md px-2xl text-on-surface-card">
                        <span className="font-body text-body-md">
                          {g.whitePlayer} vs {g.blackPlayer}
                        </span>
                        <span className="font-mono text-mono-sm text-on-surface-muted ml-xs">
                          ({g.result})
                        </span>
                      </td>
                      <td className="py-md px-lg text-on-surface-muted font-body text-body-sm">
                        {g.userSide === 'WHITE' ? 'Blancas' : 'Negras'}
                      </td>
                      <td className="py-md px-lg text-on-surface-card font-mono text-mono-md">
                        {g.playedMoveSan && g.plyNumber
                          ? `${formatMoveNumber(g.plyNumber)} ${g.playedMoveSan}`
                          : 'Sin desviación'}
                      </td>
                      <td className="py-md px-lg">
                        {g.severity ? (
                          <span
                            className={`inline-flex items-center px-sm py-xs rounded-sm border uppercase tracking-wider ${severityClasses(
                              g.severity
                            )}`}
                          >
                            <span className="font-label text-label-sm">
                              {severityLabel(g.severity)}
                            </span>
                          </span>
                        ) : (
                          <span className="text-on-surface-subtle">—</span>
                        )}
                      </td>
                      <td className="py-md px-lg font-mono text-mono-md text-error tabular-nums">
                        {g.centipawnLoss !== null
                          ? `-${formatPawns(g.centipawnLoss, false)} peones`
                          : '—'}
                      </td>
                      <td className="py-md px-2xl text-right">
                        <button
                          type="button"
                          onClick={() => handleInspectGame(g.id)}
                          className="inline-flex items-center justify-center px-md py-xs rounded-sm bg-surface-elevated border border-border-subtle text-on-surface-elevated hover:border-border-hover transition-colors duration-150 ease-out cursor-pointer"
                        >
                          <span className="font-label text-label-md">Ver</span>
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </article>
      </section>
    </main>
  );
}
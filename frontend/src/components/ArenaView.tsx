import { useEffect, useState } from 'react';
import { Chess, type Square } from 'chess.js';
import { Chessboard } from 'react-chessboard';
import { api } from '../api';
import type { AttemptResponse, FsrsRating, QueueCardDto } from '../types';

interface ArenaViewProps {
  focusCardId: string | null;
  onClearFocus: () => void;
  onQueueChanged: () => Promise<void>;
}

type ArenaPhase = 'PLAYING' | 'CHOOSE_RATING' | 'RESULT';

function stateLabel(state: string): string {
  switch (state) {
    case 'LEARNING':
      return 'Aprendiendo';
    case 'REVIEW':
      return 'En repaso';
    case 'RELEARNING':
      return 'Reaprendiendo';
    default:
      return state;
  }
}

function ratingLabel(rating: FsrsRating): string {
  switch (rating) {
    case 'AGAIN':
      return 'Repetir';
    case 'HARD':
      return 'Difícil';
    case 'GOOD':
      return 'Bien';
    case 'EASY':
      return 'Fácil';
  }
}

export function ArenaView({ focusCardId, onClearFocus, onQueueChanged }: ArenaViewProps) {
  const [cards, setCards] = useState<QueueCardDto[]>([]);
  const [currentCard, setCurrentCard] = useState<QueueCardDto | null>(null);
  const [boardFen, setBoardFen] = useState('');
  const [phase, setPhase] = useState<ArenaPhase>('PLAYING');
  const [hintsUsed, setHintsUsed] = useState(0);
  const [hintText, setHintText] = useState<string | null>(null);
  const [cardStartedAt, setCardStartedAt] = useState<number>(Date.now());
  const [pendingMove, setPendingMove] = useState<{ moveUci: string; durationMs: number } | null>(null);
  const [attemptResult, setAttemptResult] = useState<AttemptResponse | null>(null);
  const [arrows, setArrows] = useState<{ startSquare: string; endSquare: string; color: string }[]>([]);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [pulling, setPulling] = useState(false);
  const [addedAlt, setAddedAlt] = useState(false);

  const setupCard = (card: QueueCardDto | null) => {
    setCurrentCard(card);
    setBoardFen(card?.fen ?? '');
    setPhase('PLAYING');
    setHintsUsed(0);
    setHintText(null);
    setPendingMove(null);
    setAttemptResult(null);
    setArrows([]);
    setErrorMsg(null);
    setAddedAlt(false);
    setCardStartedAt(Date.now());
  };

  const loadQueue = async (preferredCardId: string | null) => {
    setLoading(true);
    setInfoMsg(null);
    try {
      const queue = await api.getQueue();
      setCards(queue.cards);
      const preferred = preferredCardId
        ? queue.cards.find((c) => c.learningCardId === preferredCardId)
        : undefined;
      setupCard(preferred ?? queue.cards[0] ?? null);
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : 'Error cargando cola de práctica.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadQueue(focusCardId);
  }, [focusCardId]);

  const submitAttempt = async (
    exerciseId: string,
    payload: {
      moveUci: string;
      durationMs: number;
      hintsUsed: number;
      requestedRating: FsrsRating | null;
    }
  ) => {
    try {
      const result = await api.submitAttempt(exerciseId, payload);
      setAttemptResult(result);
      setPhase('RESULT');

      if (!result.wasAccepted && currentCard) {
        setBoardFen(currentCard.fen);
        const expected = result.acceptedMoves[0]?.moveUci;
        if (expected && expected.length >= 4) {
          setArrows([
            {
              startSquare: expected.slice(0, 2),
              endSquare: expected.slice(2, 4),
              color: 'rgba(16, 185, 129, 0.92)',
            },
          ]);
        }
      }
      await onQueueChanged();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Error registrando intento.');
      if (currentCard) setBoardFen(currentCard.fen);
      setPhase('PLAYING');
    }
  };

  const handlePieceDrop = ({
    sourceSquare,
    targetSquare,
  }: {
    piece: { isSparePiece: boolean; position: string; pieceType: string };
    sourceSquare: string;
    targetSquare: string | null;
  }): boolean => {
    if (!currentCard || phase !== 'PLAYING' || !targetSquare || targetSquare === sourceSquare) {
      return false;
    }

    const chess = new Chess(currentCard.fen);
    const pieceOnFrom = chess.get(sourceSquare as Square);
    const isPromotion =
      pieceOnFrom?.type === 'p' &&
      ((pieceOnFrom.color === 'w' && targetSquare[1] === '8') ||
        (pieceOnFrom.color === 'b' && targetSquare[1] === '1'));

    let move;
    try {
      move = chess.move({
        from: sourceSquare,
        to: targetSquare,
        ...(isPromotion ? { promotion: 'q' } : {}),
      });
    } catch {
      setErrorMsg('Movimiento ilegal según las reglas del ajedrez.');
      return false;
    }

    const moveUci = `${move.from}${move.to}${move.promotion ?? ''}`.toLowerCase();
    const durationMs = Math.max(100, Date.now() - cardStartedAt);
    setBoardFen(chess.fen());
    setErrorMsg(null);

    const isAccepted = currentCard.acceptedMoveUcis.some(
      (u) => u.toLowerCase() === moveUci
    );

    if (isAccepted && hintsUsed === 0) {
      setPendingMove({ moveUci, durationMs });
      setPhase('CHOOSE_RATING');
    } else {
      void submitAttempt(currentCard.exerciseId, {
        moveUci,
        durationMs,
        hintsUsed,
        requestedRating: null,
      });
    }
    return true;
  };

  const handleChooseRating = (rating: FsrsRating) => {
    if (!currentCard || !pendingMove) return;
    void submitAttempt(currentCard.exerciseId, {
      moveUci: pendingMove.moveUci,
      durationMs: pendingMove.durationMs,
      hintsUsed,
      requestedRating: rating,
    });
  };

  const handleHint = () => {
    if (!currentCard || phase !== 'PLAYING') return;
    const first = currentCard.acceptedMoveUcis[0];
    setHintsUsed(1);
    if (first && first.length >= 2) {
      setHintText(
        `Pista: mueve la pieza situada en ${first.slice(0, 2).toUpperCase()} (se calificará automáticamente como Difícil).`
      );
    }
  };

  const handleNextCard = () => {
    onClearFocus();
    void loadQueue(null);
  };

  const handleAddAsAlternative = async () => {
    if (!attemptResult) return;
    try {
      await api.addAcceptedMove(attemptResult.exerciseId, {
        moveUci: attemptResult.submittedMoveUci,
        acceptanceType: 'ENGINE_EQUAL',
        explanation: 'Añadida como alternativa sólida desde la Arena.',
      });
      setAddedAlt(true);
      await onQueueChanged();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'No se pudo añadir la alternativa.');
    }
  };

  const handlePullUpcoming = async () => {
    setPulling(true);
    setErrorMsg(null);
    setInfoMsg(null);
    try {
      const updated = await api.pullUpcoming();
      setCards(updated.cards);
      await onQueueChanged();
      if (updated.cards.length > 0) {
        setupCard(updated.cards[0]);
      } else {
        setInfoMsg('Ya repasaste todas las tarjetas programadas por hoy. Vuelve cuando venzan tus repasos FSRS o importa una partida con errores.');
      }
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : 'No se pudieron adelantar tarjetas.');
    } finally {
      setPulling(false);
    }
  };

  if (loading) {
    return (
      <main className="flex-1 w-full max-w-[1120px] mx-auto px-2xl py-2xl">
        <div className="bg-surface-card border border-border-subtle rounded-lg p-2xl">
          <p className="font-body text-body-md text-on-surface-muted">Cargando cola de entrenamiento...</p>
        </div>
      </main>
    );
  }

  if (!currentCard) {
    return (
      <main className="flex-1 w-full max-w-[1120px] mx-auto px-2xl py-2xl">
        <div className="bg-surface-card border border-border-subtle rounded-lg p-2xl flex flex-col gap-lg">
          <h2 className="font-headline text-headline-lg text-on-surface-card">Arena de Práctica</h2>
          <div className="rounded-md bg-primary-container border border-primary/40 px-lg py-md flex items-center gap-md">
            <span className="material-symbols-outlined text-headline-lg text-primary shrink-0" aria-hidden="true">
              check_circle
            </span>
            <p className="font-body text-body-md text-on-primary-container">
              ¡Al día! No tienes tarjetas vencidas en tu cola en este momento.
            </p>
          </div>
          <p className="font-body text-body-sm text-on-surface-muted">
            Por defecto mostramos máximo 5 tarjetas nuevas al día para consolidar la memoria. Si quieres seguir practicando ahora, puedes adelantar las siguientes líneas de tu repertorio o importar una partida en el Laboratorio.
          </p>

          {infoMsg && (
            <div className="rounded-md bg-secondary-container/60 border border-secondary/40 px-lg py-md text-body-sm text-on-secondary-container">
              {infoMsg}
            </div>
          )}

          {errorMsg && (
            <div className="rounded-md bg-error-container/70 border border-error/40 px-lg py-md text-body-sm text-on-error-container">
              {errorMsg}
            </div>
          )}

          <div>
            <button
              type="button"
              disabled={pulling}
              onClick={handlePullUpcoming}
              className="inline-flex items-center gap-sm px-lg py-sm rounded-md bg-secondary-cta text-on-secondary-cta hover:opacity-90 disabled:opacity-50 transition-opacity duration-150 ease-out cursor-pointer"
            >
              <span className="font-label text-label-lg font-semibold">
                {pulling ? 'Cargando...' : 'Adelantar 5 tarjetas del repertorio →'}
              </span>
            </button>
          </div>
        </div>
      </main>
    );
  }

  return (
    <main className="flex-1 w-full max-w-[1120px] mx-auto px-2xl py-2xl">
      <div className="grid grid-cols-1 lg:grid-cols-[520px_1fr] gap-2xl items-stretch">
        {/* Izquierda: Tablero */}
        <section className="flex">
          <article className="w-full bg-surface-card border border-border-subtle rounded-lg p-2xl shadow-xl flex flex-col gap-xl">
            <header className="flex flex-wrap items-start justify-between gap-md pb-lg border-b border-border-subtle">
              <div className="flex flex-col gap-xs">
                <h2 className="font-headline text-headline-lg text-on-surface-card">
                  {currentCard.repertoireName}
                </h2>
                <p className="font-body text-body-sm text-on-surface-muted tabular-nums">
                  Juegan {currentCard.playerSide === 'WHITE' ? 'Blancas' : 'Negras'} · Cola pendiente: {cards.length}
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-sm">
                {currentCard.originType === 'GAME_DIAGNOSTIC' && (
                  <span className="inline-flex items-center gap-xs px-md py-xs rounded-full bg-warning-container text-on-warning-container border border-warning/40 amber-pill-glow">
                    <span className="w-1.5 h-1.5 rounded-full bg-warning shrink-0" aria-hidden="true" />
                    <span className="font-label text-label-sm">Origen: Partida</span>
                  </span>
                )}
                <span className="inline-flex items-center px-md py-xs rounded-full bg-secondary-container text-on-secondary-container border border-secondary/30 tracking-wide">
                  <span className="font-label text-label-sm">{stateLabel(currentCard.fsrsState)}</span>
                </span>
              </div>
            </header>

            <div className="flex-1 flex items-center justify-center">
              <div
                className="rounded-md overflow-hidden border border-border-hover shadow-2xl"
                style={{ width: '440px', maxWidth: '100%' }}
              >
                <Chessboard
                  options={{
                    id: 'arena-practice-board',
                    position: boardFen,
                    boardOrientation: currentCard.playerSide === 'BLACK' ? 'black' : 'white',
                    allowDragging: phase === 'PLAYING',
                    lightSquareStyle: { backgroundColor: '#cbd5e1' },
                    darkSquareStyle: { backgroundColor: '#334155' },
                    arrows,
                    onPieceDrop: handlePieceDrop,
                  }}
                />
              </div>
            </div>
          </article>
        </section>

        {/* Derecha: Coaching y FSRS */}
        <section className="flex">
          <article className="w-full bg-surface-card border border-border-subtle rounded-lg p-2xl shadow-xl flex flex-col justify-between gap-2xl">
            <div className="flex flex-col gap-md pb-xl border-b border-border-subtle">
              <div className="flex items-center justify-between gap-md">
                <h2 className="font-headline text-headline-lg text-on-surface-card">Instrucción</h2>
                {phase === 'PLAYING' && (
                  <button
                    type="button"
                    onClick={handleHint}
                    className="inline-flex items-center gap-xs px-md py-xs rounded-sm bg-surface-elevated border border-border-subtle text-on-surface-elevated hover:border-border-hover transition-colors duration-150 ease-out shrink-0 cursor-pointer"
                  >
                    <span className="material-symbols-outlined text-body-sm text-secondary" aria-hidden="true">
                      lightbulb
                    </span>
                    <span className="font-label text-label-md">Pedir pista</span>
                  </button>
                )}
              </div>
              <p className="font-body text-body-md text-on-surface-muted">
                Encuentra la jugada correcta de tu repertorio moviendo la pieza en el tablero.
              </p>

              {hintText && (
                <div className="rounded-md bg-secondary-container/60 border border-secondary/40 px-lg py-md text-body-sm text-on-secondary-container">
                  {hintText}
                </div>
              )}

              {errorMsg && (
                <div className="rounded-md bg-error-container/70 border border-error/40 px-lg py-md text-body-sm text-on-error-container">
                  {errorMsg}
                </div>
              )}
            </div>

            {phase === 'PLAYING' && (
              <div className="flex-1 flex items-center justify-center text-center px-lg">
                <p className="font-body text-body-sm text-on-surface-subtle max-w-[320px]">
                  Arrastra una pieza en el tablero para responder. El motor validará tu jugada al instante.
                </p>
              </div>
            )}

            {phase === 'CHOOSE_RATING' && (
              <div className="flex flex-col gap-lg">
                <div className="rounded-md bg-primary-container border border-primary/40 px-lg py-md flex items-center gap-md">
                  <span className="material-symbols-outlined text-headline-lg text-primary shrink-0" aria-hidden="true">
                    check_circle
                  </span>
                  <p className="font-body text-body-md text-on-primary-container">
                    ¡Correcto! ¿Qué tan fácil fue recordar esta posición?
                  </p>
                </div>

                <div className="grid grid-cols-3 gap-md">
                  <button
                    type="button"
                    onClick={() => handleChooseRating('HARD')}
                    className="flex flex-col items-center justify-center gap-xs py-md px-sm rounded-md bg-warning-container/70 border border-warning/40 text-on-warning-container hover:border-warning transition-colors duration-150 ease-out cursor-pointer"
                  >
                    <span className="font-label text-label-lg">Difícil</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => handleChooseRating('GOOD')}
                    className="flex flex-col items-center justify-center gap-xs py-md px-sm rounded-md bg-primary-container border border-primary/50 text-on-primary-container hover:border-primary transition-colors duration-150 ease-out cursor-pointer"
                  >
                    <span className="font-label text-label-lg">Bien</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => handleChooseRating('EASY')}
                    className="flex flex-col items-center justify-center gap-xs py-md px-sm rounded-md bg-secondary-container/70 border border-secondary/40 text-on-secondary-container hover:border-secondary transition-colors duration-150 ease-out cursor-pointer"
                  >
                    <span className="font-label text-label-lg">Fácil</span>
                  </button>
                </div>
              </div>
            )}

            {phase === 'RESULT' && attemptResult && (
              <div className="flex flex-col gap-lg">
                {attemptResult.feedbackKind === 'OPTIMAL' && (
                  <div className="rounded-md bg-primary-container border border-primary/40 px-lg py-md flex items-center gap-md">
                    <span className="material-symbols-outlined text-headline-lg text-primary shrink-0" aria-hidden="true">
                      check_circle
                    </span>
                    <p className="font-body text-body-md text-on-primary-container">
                      <strong>Óptima:</strong> <span className="font-mono">{attemptResult.submittedMoveSan}</span> es la línea principal ({ratingLabel(attemptResult.appliedRating)}).
                    </p>
                  </div>
                )}

                {attemptResult.feedbackKind === 'VALID_ALTERNATIVE' && (
                  <div className="rounded-md bg-secondary-container/80 border border-secondary/40 px-lg py-md flex items-center gap-md">
                    <span className="material-symbols-outlined text-headline-lg text-secondary shrink-0" aria-hidden="true">
                      alt_route
                    </span>
                    <p className="font-body text-body-md text-on-secondary-container">
                      <strong>Alternativa válida:</strong> <span className="font-mono">{attemptResult.submittedMoveSan}</span> ({ratingLabel(attemptResult.appliedRating)}). Existe una línea principal preferida.
                    </p>
                  </div>
                )}

                {attemptResult.feedbackKind === 'OFF_BOOK_PLAYABLE' && (
                  <div className="rounded-md bg-warning-container/80 border border-warning/40 px-lg py-md flex flex-col gap-sm">
                    <div className="flex items-center gap-md">
                      <span className="material-symbols-outlined text-headline-lg text-warning shrink-0" aria-hidden="true">
                        warning
                      </span>
                      <p className="font-body text-body-md text-on-warning-container">
                        <strong>Jugable fuera de libro:</strong> <span className="font-mono">{attemptResult.submittedMoveSan}</span> es sólida
                        {attemptResult.centipawnLoss !== null &&
                          ` (diferencia ${(attemptResult.centipawnLoss / 100).toFixed(2)} peones)`}
                        , pero se esperaba{' '}
                        <strong className="font-mono">
                          {attemptResult.acceptedMoves.map((m) => m.moveSan).join(' / ')}
                        </strong>.
                      </p>
                    </div>

                    {attemptResult.repertoireEditable && !addedAlt && (
                      <button
                        type="button"
                        onClick={handleAddAsAlternative}
                        className="self-start px-md py-xs rounded-sm bg-surface-elevated border border-warning/50 text-on-warning-container font-label text-label-md hover:border-warning cursor-pointer"
                      >
                        + Añadir {attemptResult.submittedMoveSan} como alternativa al repertorio
                      </button>
                    )}

                    {addedAlt && (
                      <span className="font-label text-label-sm text-on-primary-container">
                        ✓ Guardada como alternativa (ENGINE_EQUAL) para futuros repasos.
                      </span>
                    )}
                  </div>
                )}

                {attemptResult.feedbackKind === 'TACTICAL_ERROR' && (
                  <div className="rounded-md bg-error-container/80 border border-error/40 px-lg py-md flex items-center gap-md">
                    <span className="material-symbols-outlined text-headline-lg text-error shrink-0" aria-hidden="true">
                      cancel
                    </span>
                    <p className="font-body text-body-md text-on-error-container">
                      <strong>Error táctico:</strong> jugaste <span className="font-mono">{attemptResult.submittedMoveSan}</span>
                      {attemptResult.centipawnLoss !== null &&
                        ` (-${(attemptResult.centipawnLoss / 100).toFixed(2)} peones)`}
                      . La jugada del repertorio es{' '}
                      <strong className="font-mono">
                        {attemptResult.acceptedMoves.map((m) => m.moveSan).join(' / ')}
                      </strong>.
                    </p>
                  </div>
                )}

                {attemptResult.explanation && (
                  <p className="font-body text-body-sm text-on-surface-muted">{attemptResult.explanation}</p>
                )}

                <footer className="flex flex-col gap-lg pt-xl border-t border-border-subtle">
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-md bg-surface-input border border-border-subtle rounded-md p-lg">
                    <div className="flex flex-col gap-xs">
                      <span className="font-label text-label-md text-on-surface-muted">Estado FSRS</span>
                      <span className="font-mono text-mono-md text-secondary">
                        {stateLabel(attemptResult.newState)}
                      </span>
                    </div>
                    <div className="flex flex-col gap-xs">
                      <span className="font-label text-label-md text-on-surface-muted">Próximo repaso</span>
                      <span className="font-mono text-mono-md text-on-surface-card tabular-nums">
                        {new Date(attemptResult.nextDueAt).toLocaleString()}
                      </span>
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={handleNextCard}
                    className="w-full inline-flex items-center justify-center gap-sm px-lg py-md rounded-md bg-primary text-on-primary hover:opacity-90 transition-opacity duration-150 ease-out cursor-pointer"
                  >
                    <span className="font-label text-label-lg font-semibold">Siguiente tarjeta →</span>
                  </button>
                </footer>
              </div>
            )}
          </article>
        </section>
      </div>
    </main>
  );
}
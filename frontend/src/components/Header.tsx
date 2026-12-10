import type { SystemCapabilities } from '../types';

export type ActiveTab = 'lab' | 'repertoires' | 'arena';

interface HeaderProps {
  activeTab: ActiveTab;
  onTabChange: (tab: ActiveTab) => void;
  dueCount: number;
  hasDiagnosticPending: boolean;
  capabilities: SystemCapabilities | null;
}

export function Header({
  activeTab,
  onTabChange,
  dueCount,
  hasDiagnosticPending,
  capabilities,
}: HeaderProps) {
  const engineReady = capabilities?.status === 'UP' && capabilities.stockfish.available;

  return (
    <header className="sticky top-0 z-30 border-b border-border-subtle bg-surface/95 backdrop-blur">
      <div className="max-w-[1280px] mx-auto px-2xl py-md flex flex-wrap items-center justify-between gap-lg">
        <div className="flex items-center gap-md">
          <div className="w-10 h-10 rounded-md bg-surface-card border border-border-subtle flex items-center justify-center shrink-0">
            <span className="font-headline text-headline-lg text-primary leading-none" aria-hidden="true">
              ♞
            </span>
          </div>
          <div className="flex flex-col">
            <h1 className="font-title text-title-md text-on-surface">Chess Intelligence Platform</h1>
            <p className="font-label text-label-md text-on-surface-muted">
              Partida real → Grafo PGN → Desviación Stockfish → FSRS-5
            </p>
          </div>
        </div>

        <nav aria-label="Navegación principal" className="min-w-0 max-w-full">
          <div
            role="tablist"
            aria-label="Vistas de entrenamiento"
            className="flex flex-wrap items-center gap-xs p-xs rounded-md bg-surface-input border border-border-subtle"
          >
            <button
              role="tab"
              type="button"
              aria-selected={activeTab === 'lab'}
              onClick={() => onTabChange('lab')}
              className={`inline-flex items-center gap-sm px-md py-xs rounded-sm shrink-0 transition-colors duration-150 ease-out cursor-pointer ${
                activeTab === 'lab'
                  ? 'bg-surface-elevated text-on-surface'
                  : 'text-on-surface-muted hover:text-on-surface'
              }`}
            >
              <span className="font-label text-label-lg">Laboratorio de Partidas</span>
            </button>

            <button
              role="tab"
              type="button"
              aria-selected={activeTab === 'repertoires'}
              onClick={() => onTabChange('repertoires')}
              className={`inline-flex items-center gap-sm px-md py-xs rounded-sm shrink-0 transition-colors duration-150 ease-out cursor-pointer ${
                activeTab === 'repertoires'
                  ? 'bg-surface-elevated text-on-surface'
                  : 'text-on-surface-muted hover:text-on-surface'
              }`}
            >
              <span className="font-label text-label-lg">Repertorios y Grafo</span>
            </button>

            <button
              role="tab"
              type="button"
              aria-selected={activeTab === 'arena'}
              onClick={() => onTabChange('arena')}
              className={`inline-flex items-center gap-sm px-md py-xs rounded-sm shrink-0 transition-colors duration-150 ease-out cursor-pointer ${
                activeTab === 'arena'
                  ? 'bg-surface-elevated text-on-surface'
                  : 'text-on-surface-muted hover:text-on-surface'
              }`}
            >
              <span className="font-label text-label-lg">Arena de Práctica</span>
              <span
                className={`inline-flex items-center px-sm py-0.5 rounded-full border shrink-0 tabular-nums ${
                  hasDiagnosticPending
                    ? 'bg-warning-container text-on-warning-container border-warning/40 amber-pill-glow'
                    : 'bg-surface-card text-on-surface-muted border-border-subtle'
                }`}
              >
                <span className="font-label text-label-sm">Pendientes ({dueCount})</span>
              </span>
            </button>
          </div>
        </nav>

        <div className="flex items-center shrink-0">
          <span
            role="status"
            className="inline-flex items-center gap-sm px-md py-xs rounded-full bg-surface-card border border-border-subtle text-on-surface-card"
          >
            <span
              className={`w-2 h-2 rounded-full shrink-0 ${
                engineReady ? 'bg-primary engine-dot-glow' : 'bg-warning'
              }`}
              aria-hidden="true"
            />
            <span className="font-mono text-mono-sm text-on-surface-card">
              {capabilities
                ? capabilities.stockfish.available
                  ? `${capabilities.stockfish.name ?? 'Stockfish'} · Listo`
                  : 'Stockfish · Sin conexión'
                : 'Comprobando motor...'}
            </span>
          </span>
        </div>
      </div>
    </header>
  );
}
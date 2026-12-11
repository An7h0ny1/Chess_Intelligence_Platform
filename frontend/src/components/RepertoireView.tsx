import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Background,
  Controls,
  MarkerType,
  Position,
  ReactFlow,
  type Edge as FlowEdge,
  type Node as FlowNode,
} from '@xyflow/react';
import { Chess, type Square } from 'chess.js';
import { Chessboard } from 'react-chessboard';
import { ApiError, api } from '../api';
import type {
  GraphEdgeDto,
  GraphNodeDto,
  ImportMode,
  ImportReportResponse,
  MoveRole,
  PlayerSide,
  RepertoireGraphResponse,
  RepertoireSummary,
} from '../types';

interface RepertoireViewProps {
  onDataChanged: () => Promise<void>;
}

type StudioMode = 'explore' | 'import';

const NAG_LABELS: Record<string, string> = {
  $1: '!',
  $2: '?',
  $3: '!!',
  $4: '??',
  $5: '!?',
  $6: '?!',
};

function roleLabel(role: MoveRole): string {
  switch (role) {
    case 'MAINLINE':
      return 'Principal';
    case 'ALTERNATIVE':
      return 'Alternativa';
    case 'TRAP':
      return 'Trampa';
  }
}

function roleBadgeClasses(role: MoveRole): string {
  switch (role) {
    case 'MAINLINE':
      return 'bg-primary-container text-on-primary-container border-primary/30';
    case 'ALTERNATIVE':
      return 'bg-secondary-container text-on-secondary-container border-secondary/30';
    case 'TRAP':
      return 'bg-warning-container text-on-warning-container border-warning/30';
  }
}

function formatNags(nags: string[]): string {
  return nags.map((n) => NAG_LABELS[n] ?? n).join('');
}

export function RepertoireView({ onDataChanged }: RepertoireViewProps) {
  const [repertoires, setRepertoires] = useState<RepertoireSummary[]>([]);
  const [selectedRepId, setSelectedRepId] = useState<string>('');
  const [graph, setGraph] = useState<RepertoireGraphResponse | null>(null);
  const [selectedNodeId, setSelectedNodeId] = useState<string | null>(null);
  const [maxDepth, setMaxDepth] = useState<number | undefined>(undefined);
  const [studioMode, setStudioMode] = useState<StudioMode>('explore');

  // Crear nuevo repertorio
  const [showCreateForm, setShowCreateForm] = useState(false);
  const [newName, setNewName] = useState('');
  const [newSide, setNewSide] = useState<PlayerSide>('BLACK');
  const [newDesc, setNewDesc] = useState('');

  // Importador PGN
  const [pgnText, setPgnText] = useState('');
  const [importMode, setImportMode] = useState<ImportMode>('MERGE');
  const [overwriteText, setOverwriteText] = useState(false);
  const [importReport, setImportReport] = useState<ImportReportResponse | null>(null);
  const [importErrors, setImportErrors] = useState<string[]>([]);
  const [importing, setImporting] = useState(false);
  const pgnTextareaRef = useRef<HTMLTextAreaElement | null>(null);

  // Editor de aristas en tablero
  const [pendingRole, setPendingRole] = useState<MoveRole>('ALTERNATIVE');
  const [edgeNotice, setEdgeNotice] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const refreshRepertoireSummary = useCallback(async () => {
    try {
      const list = await api.listRepertoires();
      setRepertoires(list);
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : 'Error actualizando contadores.');
    }
  }, []);

  const loadGraph = useCallback(
    async (repId: string, preserveNodeId?: string | null, depthOverride?: number | undefined) => {
      try {
        const data = await api.getRepertoireGraph(repId, depthOverride);
        setGraph(data);
        if (preserveNodeId && data.nodes.some((n) => n.id === preserveNodeId)) {
          setSelectedNodeId(preserveNodeId);
        } else {
          setSelectedNodeId(data.rootNodeId ?? data.nodes[0]?.id ?? null);
        }
      } catch (e) {
        setErrorMsg(e instanceof Error ? e.message : 'No se pudo cargar el grafo.');
      }
    },
    []
  );

  const loadRepertoires = useCallback(
    async (preferId?: string, depthOverride?: number | undefined) => {
      try {
        const list = await api.listRepertoires();
        setRepertoires(list);
        const targetId =
          preferId ?? (list.some((r) => r.id === selectedRepId) ? selectedRepId : list[0]?.id ?? '');
        if (targetId) {
          setSelectedRepId(targetId);
          await loadGraph(targetId, null, depthOverride);
        }
      } catch (e) {
        setErrorMsg(e instanceof Error ? e.message : 'Error listando repertorios.');
      }
    },
    [loadGraph, selectedRepId]
  );

  useEffect(() => {
    void loadRepertoires(undefined, undefined);
  }, []);

  const selectedRep = useMemo(
    () => repertoires.find((r) => r.id === selectedRepId) ?? null,
    [repertoires, selectedRepId]
  );

  const selectedNode = useMemo<GraphNodeDto | null>(
    () => graph?.nodes.find((n) => n.id === selectedNodeId) ?? null,
    [graph, selectedNodeId]
  );

  const outgoingEdges = useMemo<GraphEdgeDto[]>(() => {
    if (!graph || !selectedNode) return [];
    return graph.edges.filter((e) => e.fromNodeId === selectedNode.id);
  }, [graph, selectedNode]);

  // Layout jerárquico limpio para @xyflow/react con estética de Stitch
  const { flowNodes, flowEdges } = useMemo(() => {
    if (!graph) {
      return { flowNodes: [] as FlowNode[], flowEdges: [] as FlowEdge[] };
    }

    const incomingEdgeByNode = new Map<string, GraphEdgeDto>();
    for (const edge of graph.edges) {
      if (!incomingEdgeByNode.has(edge.toNodeId)) {
        incomingEdgeByNode.set(edge.toNodeId, edge);
      }
    }

    const nodesByDepth = new Map<number, GraphNodeDto[]>();
    for (const n of graph.nodes) {
      const list = nodesByDepth.get(n.depth) ?? [];
      list.push(n);
      nodesByDepth.set(n.depth, list);
    }

    const fNodes: FlowNode[] = [];
    for (const [depth, levelNodes] of nodesByDepth.entries()) {
      const totalWidth = (levelNodes.length - 1) * 190;
      levelNodes.forEach((n, idx) => {
        const isSelected = n.id === selectedNodeId;
        const incoming = incomingEdgeByNode.get(n.id);
        const moveNum = n.depth > 0 ? Math.ceil(n.depth / 2) : 0;
        const prefix = n.depth === 0 ? '' : n.depth % 2 === 1 ? `${moveNum}. ` : `${moveNum}... `;
        const title =
          n.depth === 0
            ? 'Posición inicial'
            : `${prefix}${incoming ? `${incoming.moveSan}${formatNags(incoming.nags)}` : 'Posición'}`;

        let bg = '#111827';
        let border = '1.2px solid #334155';
        let textColor = '#f1f5f9';

        if (n.root) {
          bg = '#1a2234';
          border = '1.5px solid #334155';
        } else if (n.transposition) {
          bg = '#472A00';
          border = '1.8px solid #f59e0b';
          textColor = '#FFDDB8';
        } else if (incoming?.moveRole === 'MAINLINE') {
          bg = '#003824';
          border = '1.5px solid #10b981';
          textColor = '#6FFBBE';
        } else if (incoming?.moveRole === 'ALTERNATIVE') {
          bg = '#002E6A';
          border = '1.5px solid #3b82f6';
          textColor = '#ADC6FF';
        } else if (incoming?.moveRole === 'TRAP') {
          bg = '#472A00';
          border = '1.5px solid #f59e0b';
          textColor = '#FFDDB8';
        }

        if (isSelected) {
          border = '2.5px solid #10b981';
          textColor = '#f8fafc';
        }

        fNodes.push({
          id: n.id,
          position: {
            x: idx * 190 - totalWidth / 2,
            y: depth * 112,
          },
          sourcePosition: Position.Bottom,
          targetPosition: Position.Top,
          data: {
            label: (
              <div className="flex flex-col items-center gap-0.5 px-1">
                {n.transposition && (
                  <span className="text-[10px] font-semibold text-warning leading-tight">
                    ⇄ Transp.
                  </span>
                )}
                <span className="font-mono text-xs font-semibold" style={{ color: textColor }}>
                  {title}
                </span>
              </div>
            ),
          },
          style: {
            background: bg,
            color: textColor,
            border,
            borderRadius: '8px',
            padding: '7px 12px',
            minWidth: '120px',
            boxShadow: isSelected ? '0 0 0 3px rgba(16, 185, 129, 0.22)' : 'none',
            cursor: 'pointer',
          },
        });
      });
    }

    const fEdges: FlowEdge[] = graph.edges.map((e) => {
      const color =
        e.moveRole === 'MAINLINE' ? '#10b981' : e.moveRole === 'ALTERNATIVE' ? '#3b82f6' : '#f59e0b';
      return {
        id: e.id,
        source: e.fromNodeId,
        target: e.toNodeId,
        label: `${e.moveSan}${formatNags(e.nags)}`,
        animated: e.moveRole === 'TRAP',
        style: {
          stroke: color,
          strokeWidth: e.moveRole === 'MAINLINE' ? 2.4 : 1.8,
          strokeDasharray: e.moveRole === 'ALTERNATIVE' ? '6 4' : undefined,
        },
        labelStyle: { fill: '#e2e8f0', fontSize: 11, fontFamily: 'JetBrains Mono, monospace' },
        labelBgStyle: { fill: '#0b1120', fillOpacity: 0.92 },
        markerEnd: { type: MarkerType.ArrowClosed, color },
      };
    });

    return { flowNodes: fNodes, flowEdges: fEdges };
  }, [graph, selectedNodeId]);

  const handleDepthChange = (value: string) => {
    const parsed = value === 'all' ? undefined : Number(value);
    setMaxDepth(parsed);
    if (selectedRepId) {
      void loadGraph(selectedRepId, selectedNodeId, parsed);
    }
  };

  const handleCreateRepertoire = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newName.trim()) {
      setErrorMsg('El nombre del repertorio es obligatorio.');
      return;
    }
    setErrorMsg(null);
    try {
      const created = await api.createRepertoire({
        name: newName.trim(),
        playerSide: newSide,
        description: newDesc.trim() || undefined,
      });
      setNewName('');
      setNewDesc('');
      setShowCreateForm(false);
      setMaxDepth(undefined);
      await loadRepertoires(created.id, undefined);
      setStudioMode('import');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'No se pudo crear el repertorio.');
    }
  };

  const handleImportPgn = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedRepId || !pgnText.trim()) {
      setImportErrors(['Pega un texto PGN o sube un archivo .pgn antes de importar.']);
      return;
    }
    setImporting(true);
    setImportErrors([]);
    setImportReport(null);
    setErrorMsg(null);
    try {
      const report = await api.importRepertoirePgn(selectedRepId, {
        pgn: pgnText,
        mode: importMode,
        overwriteText,
        filename: 'editor-web.pgn',
      });
      setImportReport(report);
      await loadRepertoires(selectedRepId, maxDepth);
      await onDataChanged();
    } catch (err) {
      if (err instanceof ApiError && err.errors?.length) {
        setImportErrors(err.errors);
      } else {
        setImportErrors([err instanceof Error ? err.message : 'Error al importar PGN.']);
      }
    } finally {
      setImporting(false);
    }
  };

  const handleFileUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !selectedRepId) return;
    const text = await file.text();
    setPgnText(text);
    setImporting(true);
    setImportErrors([]);
    setImportReport(null);
    try {
      const report = await api.importRepertoirePgnFile(selectedRepId, file, importMode, overwriteText);
      setImportReport(report);
      await loadRepertoires(selectedRepId, maxDepth);
      await onDataChanged();
    } catch (err) {
      if (err instanceof ApiError && err.errors?.length) {
        setImportErrors(err.errors);
      } else {
        setImportErrors([err instanceof Error ? err.message : 'Error al importar archivo PGN.']);
      }
    } finally {
      setImporting(false);
      e.target.value = '';
    }
  };

  const jumpToErrorInPgn = (errorText: string) => {
    const match = errorText.match(/\(([^)]+)\):/);
    const textarea = pgnTextareaRef.current;
    if (!textarea) return;
    textarea.focus();
    if (match?.[1]) {
      const token = match[1];
      const idx = pgnText.indexOf(token);
      if (idx >= 0) {
        textarea.setSelectionRange(idx, idx + token.length);
      }
    }
  };

  const handleBoardDrop = ({
    sourceSquare,
    targetSquare,
  }: {
    piece: { isSparePiece: boolean; position: string; pieceType: string };
    sourceSquare: string;
    targetSquare: string | null;
  }): boolean => {
    if (!selectedRep || !selectedRep.editable || !selectedNode || !targetSquare || sourceSquare === targetSquare) {
      return false;
    }

    const chess = new Chess(selectedNode.canonicalFen);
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
    setErrorMsg(null);
    setEdgeNotice(null);

    void (async () => {
      try {
        const created = await api.addEdge(selectedRep.id, {
          fromNodeId: selectedNode.id,
          moveUci,
          moveRole: pendingRole,
        });
        setEdgeNotice(`Arista añadida: ${created.moveSan} (${roleLabel(created.moveRole)})`);
        await loadGraph(selectedRep.id, created.toNodeId, maxDepth);
        await refreshRepertoireSummary();
        await onDataChanged();
      } catch (err) {
        setErrorMsg(err instanceof Error ? err.message : 'No se pudo añadir la arista.');
      }
    })();

    return true;
  };

  const handleChangeEdgeRole = async (edgeId: string, newRole: MoveRole) => {
    if (!selectedRep || !selectedNode) return;
    setErrorMsg(null);
    try {
      await api.updateEdge(edgeId, { moveRole: newRole });
      await loadGraph(selectedRep.id, selectedNode.id, maxDepth);
      await refreshRepertoireSummary();
      await onDataChanged();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'No se pudo actualizar el rol.');
    }
  };

  const handleArchiveEdge = async (edgeId: string) => {
    if (!selectedRep || !selectedNode) return;
    setErrorMsg(null);
    try {
      await api.archiveEdge(edgeId);
      await loadGraph(selectedRep.id, selectedNode.id, maxDepth);
      await refreshRepertoireSummary();
      await onDataChanged();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'No se pudo archivar la arista.');
    }
  };

  const turnSideLabel = useMemo(() => {
    if (!selectedNode) return '';
    const turnPart = selectedNode.canonicalFen.split(' ')[1];
    return turnPart === 'w' ? 'Blancas' : 'Negras';
  }, [selectedNode]);

  return (
    <main className="flex-1 w-full max-w-[1280px] mx-auto px-2xl py-xl flex flex-col gap-xl">
      {/* Sub-Header Workspace Bar */}
      <section
        aria-label="Barra de repertorio"
        className="bg-surface-card border border-border-subtle rounded-lg px-xl py-md flex flex-wrap items-center justify-between gap-md"
      >
        <div className="flex flex-wrap items-center gap-md">
          <div className="min-w-[230px]">
            <label htmlFor="repertoire-select" className="sr-only">
              Seleccionar repertorio
            </label>
            <select
              id="repertoire-select"
              value={selectedRepId}
              onChange={(e) => {
                const id = e.target.value;
                setSelectedRepId(id);
                setImportReport(null);
                setImportErrors([]);
                setEdgeNotice(null);
                void loadGraph(id, null, maxDepth);
              }}
              className="w-full rounded-md bg-surface-input border border-border-subtle text-on-surface-input font-label text-label-md py-xs px-md focus:border-primary focus:outline-none"
            >
              {repertoires.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.name} ({r.playerSide === 'WHITE' ? 'Blancas' : 'Negras'}) · v{r.contentVersion}
                </option>
              ))}
            </select>
          </div>

          {selectedRep && (
            <div className="flex flex-wrap items-center gap-sm">
              <span className="inline-flex items-center px-sm py-xs rounded-full bg-surface-elevated border border-border-subtle text-on-surface-muted tabular-nums font-mono text-mono-sm">
                {selectedRep.nodeCount} nodos
              </span>
              <span className="inline-flex items-center px-sm py-xs rounded-full bg-surface-elevated border border-border-subtle text-on-surface-muted tabular-nums font-mono text-mono-sm">
                {selectedRep.edgeCount} aristas
              </span>
              <span className="inline-flex items-center px-sm py-xs rounded-full bg-warning-container text-on-warning-container border border-warning/30 tabular-nums font-mono text-mono-sm">
                {graph?.transpositions.length ?? 0} transposiciones
              </span>
            </div>
          )}

          <button
            type="button"
            onClick={() => setShowCreateForm((v) => !v)}
            className="inline-flex items-center gap-xs px-md py-xs rounded-sm bg-surface-elevated border border-border-subtle text-on-surface-elevated hover:border-border-hover transition-colors duration-150 ease-out shrink-0 cursor-pointer"
          >
            <span className="font-label text-label-md">{showCreateForm ? 'Cerrar' : '+ Nuevo'}</span>
          </button>
        </div>

        {/* Conmutador limpio: Explorar y Editar | Importar PGN */}
        <div className="inline-flex items-center gap-xs p-xs rounded-md bg-surface-input border border-border-subtle">
          <button
            type="button"
            onClick={() => setStudioMode('explore')}
            className={`inline-flex items-center px-md py-xs rounded-sm shrink-0 transition-colors duration-150 ease-out cursor-pointer ${
              studioMode === 'explore'
                ? 'bg-surface-elevated text-on-surface'
                : 'text-on-surface-muted hover:text-on-surface'
            }`}
          >
            <span className="font-label text-label-md">Explorar y Editar</span>
          </button>
          <button
            type="button"
            onClick={() => setStudioMode('import')}
            className={`inline-flex items-center px-md py-xs rounded-sm shrink-0 transition-colors duration-150 ease-out cursor-pointer ${
              studioMode === 'import'
                ? 'bg-surface-elevated text-on-surface'
                : 'text-on-surface-muted hover:text-on-surface'
            }`}
          >
            <span className="font-label text-label-md">Importar PGN</span>
          </button>
        </div>
      </section>

      {errorMsg && (
        <div className="rounded-md bg-error-container/70 border border-error/40 px-lg py-md text-body-sm text-on-error-container">
          {errorMsg}
        </div>
      )}

      {/* Formulario compacto para crear nuevo repertorio */}
      {showCreateForm && (
        <form
          onSubmit={handleCreateRepertoire}
          className="bg-surface-card border border-border-subtle rounded-lg p-xl flex flex-wrap items-end gap-md shadow-xl"
        >
          <div className="flex-1 min-w-[200px] flex flex-col gap-xs">
            <label className="font-label text-label-md text-on-surface-muted">Nombre del repertorio</label>
            <input
              type="text"
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="Ej. Caro-Kann Clásica"
              className="rounded-md bg-surface-input border border-border-subtle text-on-surface-input px-md py-xs text-body-sm"
            />
          </div>

          <div className="flex flex-col gap-xs">
            <label className="font-label text-label-md text-on-surface-muted">Bando</label>
            <select
              value={newSide}
              onChange={(e) => setNewSide(e.target.value as PlayerSide)}
              className="rounded-md bg-surface-input border border-border-subtle text-on-surface-input px-md py-xs text-body-sm"
            >
              <option value="WHITE">Blancas</option>
              <option value="BLACK">Negras</option>
            </select>
          </div>

          <div className="flex-1 min-w-[220px] flex flex-col gap-xs">
            <label className="font-label text-label-md text-on-surface-muted">Descripción (opcional)</label>
            <input
              type="text"
              value={newDesc}
              onChange={(e) => setNewDesc(e.target.value)}
              placeholder="Repertorio contra 1. e4"
              className="rounded-md bg-surface-input border border-border-subtle text-on-surface-input px-md py-xs text-body-sm"
            />
          </div>

          <button
            type="submit"
            className="px-lg py-xs rounded-md bg-primary text-on-primary font-label text-label-md font-semibold cursor-pointer"
          >
            Crear repertorio
          </button>
        </form>
      )}

      {/* MODO 1: EXPLORAR Y EDITAR (Grafo + Inspector lateral) */}
      {studioMode === 'explore' && (
        <div className="grid grid-cols-1 lg:grid-cols-[1fr_430px] gap-2xl items-stretch">
          {/* Izquierda: Mapa de variantes */}
          <section className="flex min-w-0">
            <article className="w-full bg-surface-card border border-border-subtle rounded-lg p-xl shadow-xl flex flex-col gap-lg min-h-[620px]">
              <header className="flex flex-wrap items-center justify-between gap-md">
                <h2 className="font-headline text-headline-lg text-on-surface-card">
                  Mapa de variantes
                </h2>

                <div className="flex flex-wrap items-center gap-md">
                  <div className="flex flex-wrap items-center gap-md">
                    <span className="inline-flex items-center gap-xs text-on-surface-muted">
                      <span className="w-2 h-2 rounded-full bg-primary shrink-0" aria-hidden="true" />
                      <span className="font-label text-label-sm">Principal</span>
                    </span>
                    <span className="inline-flex items-center gap-xs text-on-surface-muted">
                      <span className="w-2 h-2 rounded-full bg-secondary shrink-0" aria-hidden="true" />
                      <span className="font-label text-label-sm">Alternativa</span>
                    </span>
                    <span className="inline-flex items-center gap-xs text-on-surface-muted">
                      <span className="w-2 h-2 rounded-full bg-warning shrink-0" aria-hidden="true" />
                      <span className="font-label text-label-sm">Trampa</span>
                    </span>
                    <span className="inline-flex items-center gap-xs text-on-warning-container">
                      <span className="font-mono text-mono-sm" aria-hidden="true">⇄</span>
                      <span className="font-label text-label-sm">Transposición</span>
                    </span>
                  </div>

                  <div>
                    <label htmlFor="depth-filter" className="sr-only">
                      Filtro de profundidad
                    </label>
                    <select
                      id="depth-filter"
                      value={maxDepth === undefined ? 'all' : String(maxDepth)}
                      onChange={(e) => handleDepthChange(e.target.value)}
                      className="rounded-sm bg-surface-input border border-border-subtle text-on-surface-input font-label text-label-sm py-xs px-sm focus:border-primary focus:outline-none"
                    >
                      <option value="all">Todas las jugadas</option>
                      <option value="6">Hasta jugada 3</option>
                      <option value="10">Hasta jugada 5</option>
                    </select>
                  </div>
                </div>
              </header>

              <div className="flex-1 w-full rounded-md bg-surface-input border border-border-subtle overflow-hidden min-h-[520px]">
                <ReactFlow
                  nodes={flowNodes}
                  edges={flowEdges}
                  onNodeClick={(_, node) => setSelectedNodeId(node.id)}
                  nodesDraggable={false}
                  nodesConnectable={false}
                  fitView
                  forceColorMode="dark"
                >
                  <Background color="#334155" gap={20} />
                  <Controls />
                </ReactFlow>
              </div>
            </article>
          </section>

          {/* Derecha: Inspector y Editor */}
          <section className="flex">
            <article className="w-full bg-surface-card border border-border-subtle rounded-lg p-xl shadow-xl flex flex-col gap-lg">
              {!selectedNode ? (
                <p className="font-body text-body-sm text-on-surface-muted">
                  Selecciona un nodo del mapa para ver la posición, sus transposiciones y sus jugadas.
                </p>
              ) : (
                <>
                  <header className="flex flex-wrap items-center justify-between gap-sm pb-md border-b border-border-subtle">
                    <div className="flex flex-col gap-xs">
                      <h2 className="font-title text-title-md text-on-surface-card">
                        Turno de {turnSideLabel} {selectedNode.userTurn ? '(Tu turno)' : '(Rival)'}
                      </h2>
                      <span className="font-mono text-mono-sm text-on-surface-muted tabular-nums">
                        Profundidad {selectedNode.depth}
                      </span>
                    </div>

                    {selectedRep?.editable && (
                      <span className="inline-flex items-center gap-xs px-sm py-xs rounded-full bg-primary-container text-on-primary-container border border-primary/40">
                        <span className="w-1.5 h-1.5 rounded-full bg-primary shrink-0" aria-hidden="true" />
                        <span className="font-label text-label-sm">Editable</span>
                      </span>
                    )}
                  </header>

                  {selectedNode.transposition && (
                    <div className="rounded-md bg-warning-container/60 border border-warning/40 p-md flex flex-col gap-sm">
                      <p className="font-label text-label-md text-on-warning-container">
                        ⇄ Esta posición también se alcanza vía:
                      </p>
                      <div className="flex flex-wrap items-center gap-xs">
                        {selectedNode.transpositionPaths.map((p, idx) => (
                          <span
                            key={idx}
                            className="px-sm py-xs rounded-sm bg-surface-input border border-warning/30 text-on-warning-container font-mono text-mono-sm"
                          >
                            {p.formattedLine}
                          </span>
                        ))}
                      </div>
                    </div>
                  )}

                  <div className="flex flex-col items-center gap-md">
                    <div
                      className="rounded-md overflow-hidden border border-border-hover shadow-lg"
                      style={{ width: '340px', maxWidth: '100%' }}
                    >
                      <Chessboard
                        options={{
                          id: 'repertoire-explorer-board',
                          position: selectedNode.canonicalFen,
                          boardOrientation: graph?.playerSide === 'BLACK' ? 'black' : 'white',
                          allowDragging: Boolean(selectedRep?.editable),
                          lightSquareStyle: { backgroundColor: '#cbd5e1' },
                          darkSquareStyle: { backgroundColor: '#334155' },
                          onPieceDrop: handleBoardDrop,
                        }}
                      />
                    </div>

                    {selectedRep?.editable && (
                      <div className="w-full bg-surface-input border border-border-subtle rounded-md p-sm flex flex-col items-center gap-sm">
                        <span className="font-label text-label-sm text-on-surface-muted">
                          Arrastra una pieza para añadir como:
                        </span>
                        <div className="grid grid-cols-3 gap-xs w-full">
                          {(['MAINLINE', 'ALTERNATIVE', 'TRAP'] as MoveRole[]).map((role) => {
                            const active = pendingRole === role;
                            return (
                              <button
                                key={role}
                                type="button"
                                onClick={() => setPendingRole(role)}
                                className={`py-xs px-sm rounded-sm border transition-colors duration-150 ease-out cursor-pointer font-label text-label-sm ${
                                  active
                                    ? roleBadgeClasses(role)
                                    : 'bg-surface-card border-border-subtle text-on-surface-muted hover:text-on-surface'
                                }`}
                              >
                                {roleLabel(role)}
                              </button>
                            );
                          })}
                        </div>
                      </div>
                    )}
                  </div>

                  {edgeNotice && (
                    <div className="rounded-md bg-primary-container/60 border border-primary/40 px-md py-xs text-body-sm text-on-primary-container">
                      {edgeNotice}
                    </div>
                  )}

                  {selectedNode.explanation && (
                    <p className="font-body text-body-sm text-on-surface-muted bg-surface-input rounded-md p-md border border-border-subtle">
                      {selectedNode.explanation}
                    </p>
                  )}

                  <div className="flex flex-col gap-sm pt-sm border-t border-border-subtle">
                    <h3 className="font-label text-label-md text-on-surface-muted">
                      Jugadas desde aquí ({outgoingEdges.length})
                    </h3>

                    {outgoingEdges.length === 0 ? (
                      <p className="font-body text-body-sm text-on-surface-subtle">
                        Final de línea en este nodo.
                      </p>
                    ) : (
                      <div className="flex flex-col gap-xs max-h-[240px] overflow-y-auto">
                        {outgoingEdges.map((edge) => (
                          <div
                            key={edge.id}
                            className="rounded-md bg-surface-input border border-border-subtle p-sm flex flex-col gap-xs"
                          >
                            <div className="flex flex-wrap items-center justify-between gap-sm">
                              <div className="flex items-center gap-sm">
                                <span className="font-mono text-mono-md font-bold text-on-surface">
                                  {edge.moveSan}
                                  {formatNags(edge.nags)}
                                </span>
                                <span
                                  className={`inline-flex items-center px-sm py-0.5 rounded-sm border font-label text-label-sm ${roleBadgeClasses(
                                    edge.moveRole
                                  )}`}
                                >
                                  {roleLabel(edge.moveRole)}
                                </span>
                              </div>

                              <div className="flex items-center gap-xs">
                                <button
                                  type="button"
                                  onClick={() => setSelectedNodeId(edge.toNodeId)}
                                  className="px-sm py-xs rounded-sm bg-surface-elevated border border-border-subtle text-on-surface-elevated hover:border-border-hover font-label text-label-sm cursor-pointer"
                                >
                                  Ir →
                                </button>

                                {selectedRep?.editable && (
                                  <>
                                    <select
                                      aria-label={`Rol de ${edge.moveSan}`}
                                      value={edge.moveRole}
                                      onChange={(e) =>
                                        handleChangeEdgeRole(edge.id, e.target.value as MoveRole)
                                      }
                                      className="rounded-sm bg-surface-card border border-border-subtle text-on-surface-muted font-label text-label-sm py-xs px-sm"
                                    >
                                      <option value="MAINLINE">Principal</option>
                                      <option value="ALTERNATIVE">Alternativa</option>
                                      <option value="TRAP">Trampa</option>
                                    </select>
                                    <button
                                      type="button"
                                      onClick={() => handleArchiveEdge(edge.id)}
                                      aria-label={`Archivar jugada ${edge.moveSan}`}
                                      title="Archivar arista"
                                      className="p-xs rounded-sm text-on-surface-muted hover:text-on-surface hover:bg-surface-elevated cursor-pointer"
                                    >
                                      <span className="material-symbols-outlined text-body-sm" aria-hidden="true">
                                        archive
                                      </span>
                                    </button>
                                  </>
                                )}
                              </div>
                            </div>

                            {edge.explanation && (
                              <span className="font-body text-body-sm text-on-surface-muted">
                                {edge.explanation}
                              </span>
                            )}
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                </>
              )}
            </article>
          </section>
        </div>
      )}

      {/* MODO 2: IMPORTAR ÁRBOL PGN */}
      {studioMode === 'import' && (
        <section aria-label="Importación PGN">
          <article className="bg-surface-card border border-border-subtle rounded-lg p-xl shadow-xl flex flex-col gap-lg">
            <header className="flex flex-wrap items-center justify-between gap-md">
              <div className="flex items-center gap-md">
                <h2 className="font-title text-title-md text-on-surface-card">
                  Importar árbol PGN en {selectedRep?.name}
                </h2>
                <span className="px-sm py-0.5 rounded-full bg-surface-elevated border border-border-subtle text-on-surface-muted font-label text-label-sm">
                  Variantes anidadas · Comentarios · TRAMPA:
                </span>
              </div>

              <label className="inline-flex items-center gap-xs px-md py-xs rounded-sm bg-surface-elevated border border-border-subtle text-on-surface-elevated hover:border-border-hover cursor-pointer">
                <span className="material-symbols-outlined text-body-sm text-primary" aria-hidden="true">
                  upload_file
                </span>
                <span className="font-label text-label-md">Subir .pgn</span>
                <input type="file" accept=".pgn,.txt" className="hidden" onChange={handleFileUpload} />
              </label>
            </header>

            <form onSubmit={handleImportPgn} className="grid grid-cols-1 lg:grid-cols-12 gap-lg items-start">
              <div className="lg:col-span-8 flex flex-col gap-sm">
                <label htmlFor="tree-pgn-input" className="sr-only">
                  Árbol PGN
                </label>
                <textarea
                  ref={pgnTextareaRef}
                  id="tree-pgn-input"
                  rows={8}
                  spellCheck={false}
                  value={pgnText}
                  onChange={(e) => setPgnText(e.target.value)}
                  placeholder="1. d4 d5 2. Bf4 (2. Nf3 Nf6 3. Bf4 e6) 2... Nf6 3. e3 *"
                  className="w-full rounded-md bg-surface-input border border-border-subtle text-on-surface-input font-mono text-mono-sm p-md focus:border-primary focus:outline-none leading-relaxed"
                />

                {importErrors.map((err, idx) => (
                  <button
                    key={idx}
                    type="button"
                    onClick={() => jumpToErrorInPgn(err)}
                    className="w-full text-left rounded-md bg-error-container border border-error/40 px-md py-sm flex items-center gap-sm hover:border-error transition-colors duration-150 ease-out cursor-pointer"
                  >
                    <span className="material-symbols-outlined text-body-md text-on-error-container shrink-0" aria-hidden="true">
                      error
                    </span>
                    <span className="font-mono text-mono-sm text-on-error-container">
                      → {err}
                    </span>
                  </button>
                ))}

                {importReport && (
                  <div className="rounded-md bg-primary-container/60 border border-primary/40 px-md py-sm flex flex-col gap-xs text-body-sm text-on-primary-container">
                    <strong>
                      Importación exitosa (v{importReport.contentVersion}) — Nodos creados: {importReport.nodesCreated}, Aristas creadas: {importReport.edgesCreated}, Archivadas: {importReport.edgesArchived}
                    </strong>
                    {importReport.warnings.map((w, idx) => (
                      <span key={idx} className="text-on-warning-container font-mono text-mono-sm">
                        ⚠ {w}
                      </span>
                    ))}
                  </div>
                )}
              </div>

              <div className="lg:col-span-4 flex flex-col gap-md bg-surface-input border border-border-subtle rounded-md p-md">
                <div className="flex flex-col gap-xs">
                  <label htmlFor="merge-mode" className="font-label text-label-sm text-on-surface-muted">
                    Estrategia de importación
                  </label>
                  <select
                    id="merge-mode"
                    value={importMode}
                    onChange={(e) => setImportMode(e.target.value as ImportMode)}
                    className="w-full rounded-sm bg-surface-card border border-border-subtle text-on-surface-input font-label text-label-md py-xs px-sm"
                  >
                    <option value="MERGE">Combinar / MERGE</option>
                    <option value="REPLACE">Reemplazar / REPLACE</option>
                  </select>
                </div>

                <label className="flex items-center justify-between gap-md cursor-pointer">
                  <span className="font-label text-label-md text-on-surface-card">
                    Sobrescribir textos existentes
                  </span>
                  <input
                    type="checkbox"
                    checked={overwriteText}
                    onChange={(e) => setOverwriteText(e.target.checked)}
                    className="rounded-sm bg-surface-card border-border-hover text-primary"
                  />
                </label>

                <button
                  type="submit"
                  disabled={importing}
                  className="w-full inline-flex items-center justify-center gap-sm px-lg py-sm rounded-md bg-primary text-on-primary hover:opacity-90 disabled:opacity-50 cursor-pointer"
                >
                  <span className="material-symbols-outlined text-body-md" aria-hidden="true">
                    account_tree
                  </span>
                  <span className="font-label text-label-lg font-semibold">
                    {importing ? 'Importando...' : 'Importar PGN'}
                  </span>
                </button>

                {importReport && (
                  <button
                    type="button"
                    onClick={() => setStudioMode('explore')}
                    className="w-full px-md py-xs rounded-sm bg-surface-elevated border border-border-subtle text-on-surface-elevated font-label text-label-md cursor-pointer"
                  >
                    Ver resultado en el Mapa →
                  </button>
                )}
              </div>
            </form>
          </article>
        </section>
      )}
    </main>
  );
}
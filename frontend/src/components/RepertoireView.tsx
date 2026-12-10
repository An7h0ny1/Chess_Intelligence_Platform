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
      return 'bg-primary-container text-on-primary-container border-primary/40';
    case 'ALTERNATIVE':
      return 'bg-secondary-container text-on-secondary-container border-secondary/40';
    case 'TRAP':
      return 'bg-warning-container text-on-warning-container border-warning/40';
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

  // Crear nuevo repertorio
  const [showCreateForm, setShowCreateForm] = useState(false);
  const [newName, setNewName] = useState('');
  const [newSide, setNewSide] = useState<PlayerSide>('BLACK');
  const [newDesc, setNewDesc] = useState('');

  // Importador PGN
  const [showImporter, setShowImporter] = useState(false);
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

  const loadGraph = useCallback(async (repId: string, preserveNodeId?: string | null) => {
    try {
      const data = await api.getRepertoireGraph(repId);
      setGraph(data);
      if (preserveNodeId && data.nodes.some((n) => n.id === preserveNodeId)) {
        setSelectedNodeId(preserveNodeId);
      } else {
        setSelectedNodeId(data.rootNodeId ?? data.nodes[0]?.id ?? null);
      }
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : 'No se pudo cargar el grafo.');
    }
  }, []);

  const loadRepertoires = useCallback(
    async (preferId?: string) => {
      try {
        const list = await api.listRepertoires();
        setRepertoires(list);
        const targetId = preferId ?? (list.some((r) => r.id === selectedRepId) ? selectedRepId : list[0]?.id ?? '');
        if (targetId) {
          setSelectedRepId(targetId);
          await loadGraph(targetId);
        }
      } catch (e) {
        setErrorMsg(e instanceof Error ? e.message : 'Error listando repertorios.');
      }
    },
    [loadGraph, selectedRepId]
  );

  const refreshRepertoireSummary = useCallback(async () => {
    try {
      const list = await api.listRepertoires();
      setRepertoires(list);
    } catch (e) {
      setErrorMsg(e instanceof Error ? e.message : 'Error actualizando contadores.');
    }
  }, []);

  useEffect(() => {
    void loadRepertoires();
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

  // Layout automático por profundidad BFS para @xyflow/react
  const { flowNodes, flowEdges } = useMemo(() => {
    if (!graph) {
      return { flowNodes: [] as FlowNode[], flowEdges: [] as FlowEdge[] };
    }

    const incomingLabelByNode = new Map<string, string>();
    for (const edge of graph.edges) {
      if (!incomingLabelByNode.has(edge.toNodeId)) {
        incomingLabelByNode.set(edge.toNodeId, `${edge.moveSan}${formatNags(edge.nags)}`);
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
      const totalWidth = (levelNodes.length - 1) * 185;
      levelNodes.forEach((n, idx) => {
        const isSelected = n.id === selectedNodeId;
        const moveNum = n.depth > 0 ? Math.ceil(n.depth / 2) : 0;
        const prefix = n.depth === 0 ? 'Inicio' : n.depth % 2 === 1 ? `${moveNum}. ` : `${moveNum}... `;
        const title = n.depth === 0 ? 'Posición inicial' : `${prefix}${incomingLabelByNode.get(n.id) ?? 'Posición'}`;

        fNodes.push({
          id: n.id,
          position: {
            x: idx * 185 - totalWidth / 2,
            y: depth * 115,
          },
          sourcePosition: Position.Bottom,
          targetPosition: Position.Top,
          data: {
            label: (
              <div className="flex flex-col items-center gap-0.5 px-1">
                <span className="font-mono text-xs font-semibold text-on-surface-card">
                  {title}
                </span>
                <div className="flex items-center gap-1">
                  <span className="text-[10px] text-on-surface-muted">
                    {n.userTurn ? 'Tu turno' : 'Rival'}
                  </span>
                  {n.transposition && (
                    <span className="px-1 rounded bg-warning-container text-on-warning-container text-[9px] font-bold">
                      ⇄ Transp.
                    </span>
                  )}
                </div>
              </div>
            ),
          },
          style: {
            background: isSelected ? '#1a2234' : '#111827',
            color: '#f1f5f9',
            border: isSelected
              ? '2px solid #10b981'
              : n.transposition
                ? '1.5px solid #f59e0b'
                : n.root
                  ? '1.5px solid #3b82f6'
                  : '1px solid #334155',
            borderRadius: '8px',
            padding: '6px 10px',
            minWidth: '140px',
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
          strokeWidth: e.moveRole === 'MAINLINE' ? 2.2 : 1.6,
          strokeDasharray: e.moveRole === 'ALTERNATIVE' ? '5 4' : undefined,
        },
        labelStyle: { fill: '#e2e8f0', fontSize: 11, fontFamily: 'JetBrains Mono, monospace' },
        labelBgStyle: { fill: '#0b1120', fillOpacity: 0.9 },
        markerEnd: { type: MarkerType.ArrowClosed, color },
      };
    });

    return { flowNodes: fNodes, flowEdges: fEdges };
  }, [graph, selectedNodeId]);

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
      await loadRepertoires(created.id);
      setShowImporter(true);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'No se pudo crear el repertorio.');
    }
  };

  const handleImportPgn = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedRepId || !pgnText.trim()) {
      setImportErrors(['Pega un texto PGN o selecciona un archivo .pgn antes de importar.']);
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
      await loadRepertoires(selectedRepId);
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
      await loadRepertoires(selectedRepId);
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

  // Enlace de error -> enfoca y selecciona el SAN problemático dentro del textarea PGN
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

  // Editor: arrastrar pieza sobre el tablero crea una nueva arista validada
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
        await loadGraph(selectedRep.id, created.toNodeId);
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
      await loadGraph(selectedRep.id, selectedNode.id);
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
      await loadGraph(selectedRep.id, selectedNode.id);
      await refreshRepertoireSummary();
      await onDataChanged();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'No se pudo archivar la arista.');
    }
  };

  return (
    <main className="flex-1 w-full max-w-[1280px] mx-auto px-2xl py-2xl flex flex-col gap-xl">
      {/* Barra superior de selección y acciones de repertorio */}
      <section className="bg-surface-card border border-border-subtle rounded-lg p-lg shadow-xl flex flex-wrap items-center justify-between gap-md">
        <div className="flex flex-wrap items-center gap-md">
          <label htmlFor="rep-select" className="font-label text-label-md text-on-surface-muted">
            Repertorio:
          </label>
          <select
            id="rep-select"
            value={selectedRepId}
            onChange={(e) => {
              const id = e.target.value;
              setSelectedRepId(id);
              setImportReport(null);
              setImportErrors([]);
              void loadGraph(id);
            }}
            className="rounded-md bg-surface-input border border-border-subtle text-on-surface-input font-label text-label-md py-xs px-md"
          >
            {repertoires.map((r) => (
              <option key={r.id} value={r.id}>
                {r.name} ({r.playerSide === 'WHITE' ? 'Blancas' : 'Negras'}) · v{r.contentVersion}
              </option>
            ))}
          </select>

          {selectedRep && (
            <span className="font-mono text-mono-sm text-on-surface-muted">
              {selectedRep.nodeCount} nodos · {selectedRep.edgeCount} aristas
            </span>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-sm">
          <button
            type="button"
            onClick={() => setShowCreateForm((v) => !v)}
            className="inline-flex items-center gap-xs px-md py-xs rounded-md bg-surface-elevated border border-border-subtle text-on-surface-elevated hover:border-border-hover cursor-pointer"
          >
            <span className="font-label text-label-md">+ Nuevo repertorio</span>
          </button>

          <button
            type="button"
            onClick={() => setShowImporter((v) => !v)}
            className="inline-flex items-center gap-xs px-md py-xs rounded-md bg-primary text-on-primary hover:opacity-90 cursor-pointer"
          >
            <span className="font-label text-label-md font-semibold">
              {showImporter ? 'Ocultar importador PGN' : 'Importar PGN'}
            </span>
          </button>
        </div>
      </section>

      {errorMsg && (
        <div className="rounded-md bg-error-container/70 border border-error/40 px-lg py-md text-body-sm text-on-error-container">
          {errorMsg}
        </div>
      )}

      {/* Crear nuevo repertorio */}
      {showCreateForm && (
        <form
          onSubmit={handleCreateRepertoire}
          className="bg-surface-card border border-border-subtle rounded-lg p-xl flex flex-wrap items-end gap-md"
        >
          <div className="flex-1 min-w-[200px] flex flex-col gap-xs">
            <label className="font-label text-label-md text-on-surface-muted">Nombre</label>
            <input
              type="text"
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="Ej. Caro-Kann Negras"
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
              placeholder="Repertorio principal contra 1. e4"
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

      {/* Importador PGN con variantes */}
      {showImporter && (
        <section className="bg-surface-card border border-border-subtle rounded-lg p-xl flex flex-col gap-lg">
          <header className="flex flex-wrap items-center justify-between gap-md">
            <div>
              <h2 className="font-headline text-headline-lg text-on-surface-card">
                Importar árbol PGN en {selectedRep?.name}
              </h2>
              <p className="font-body text-body-sm text-on-surface-muted">
                Soporta variantes anidadas, comentarios previos/posteriores, marca <code className="font-mono">TRAMPA:</code> y NAGs.
              </p>
            </div>

            <label className="inline-flex items-center gap-xs px-md py-xs rounded-md bg-surface-elevated border border-border-hover text-on-surface-elevated cursor-pointer">
              <span className="font-label text-label-md">Subir archivo .pgn</span>
              <input type="file" accept=".pgn,.txt" className="hidden" onChange={handleFileUpload} />
            </label>
          </header>

          <form onSubmit={handleImportPgn} className="flex flex-col gap-md">
            <textarea
              ref={pgnTextareaRef}
              rows={6}
              spellCheck={false}
              value={pgnText}
              onChange={(e) => setPgnText(e.target.value)}
              placeholder="1. e4 c6 2. d4 (2. Nc3 d5) 2... d5 3. Nc3 dxe4 *"
              className="w-full rounded-md bg-surface-input border border-border-subtle text-on-surface-input font-mono text-mono-md p-md focus:border-primary focus:outline-none"
            />

            <div className="flex flex-wrap items-center justify-between gap-md">
              <div className="flex flex-wrap items-center gap-lg">
                <select
                  value={importMode}
                  onChange={(e) => setImportMode(e.target.value as ImportMode)}
                  className="rounded-md bg-surface-input border border-border-subtle text-on-surface-input font-label text-label-md py-xs px-md"
                >
                  <option value="MERGE">Modo MERGE (añadir y conservar existentes)</option>
                  <option value="REPLACE">Modo REPLACE (archivar ausentes)</option>
                </select>

                <label className="inline-flex items-center gap-xs font-label text-label-md text-on-surface-muted cursor-pointer">
                  <input
                    type="checkbox"
                    checked={overwriteText}
                    onChange={(e) => setOverwriteText(e.target.checked)}
                  />
                  Sobrescribir explicaciones existentes
                </label>
              </div>

              <button
                type="submit"
                disabled={importing}
                className="px-lg py-xs rounded-md bg-primary text-on-primary font-label text-label-lg font-semibold cursor-pointer disabled:opacity-50"
              >
                {importing ? 'Importando...' : 'Importar PGN'}
              </button>
            </div>
          </form>

          {importReport && (
            <div className="rounded-md bg-primary-container/60 border border-primary/40 px-lg py-md flex flex-col gap-xs text-body-sm text-on-primary-container">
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

          {importErrors.length > 0 && (
            <div className="rounded-md bg-error-container/70 border border-error/40 px-lg py-md flex flex-col gap-xs">
              <strong className="text-body-sm text-on-error-container">
                Errores en el PGN (ningún cambio fue guardado):
              </strong>
              {importErrors.map((err, idx) => (
                <button
                  key={idx}
                  type="button"
                  onClick={() => jumpToErrorInPgn(err)}
                  className="text-left underline font-mono text-mono-sm text-on-error-container hover:text-on-surface cursor-pointer"
                >
                  → {err}
                </button>
              ))}
            </div>
          )}
        </section>
      )}

      {/* Grid principal: Grafo (izquierda) + Panel lateral (derecha) */}
      <div className="grid grid-cols-1 lg:grid-cols-[1fr_420px] gap-xl items-stretch">
        {/* Explorador visual @xyflow/react */}
        <section className="bg-surface-card border border-border-subtle rounded-lg shadow-xl overflow-hidden flex flex-col min-h-[560px]">
          <header className="px-lg py-md border-b border-border-subtle flex flex-wrap items-center justify-between gap-md">
            <h2 className="font-title text-title-md text-on-surface-card">
              Grafo del repertorio ({graph?.transpositions.length ?? 0} transposiciones)
            </h2>
            <div className="flex flex-wrap items-center gap-md text-label-md text-on-surface-muted">
              <span className="inline-flex items-center gap-1.5">
                <i className="w-3 h-0.5 bg-primary inline-block" /> Principal
              </span>
              <span className="inline-flex items-center gap-1.5">
                <i className="w-3 h-0.5 bg-secondary inline-block" /> Alternativa
              </span>
              <span className="inline-flex items-center gap-1.5">
                <i className="w-3 h-0.5 bg-warning inline-block" /> Trampa
              </span>
            </div>
          </header>

          <div className="flex-1 min-h-[500px] bg-surface-input">
            <ReactFlow
              nodes={flowNodes}
              edges={flowEdges}
              onNodeClick={(_, node) => setSelectedNodeId(node.id)}
              nodesDraggable={false}
              nodesConnectable={false}
              fitView
              forceColorMode="dark"
            >
              <Background color="#1f2937" gap={20} />
              <Controls />
            </ReactFlow>
          </div>
        </section>

        {/* Panel lateral: Tablero + Transposiciones + Editor */}
        <aside className="bg-surface-card border border-border-subtle rounded-lg p-xl shadow-xl flex flex-col gap-lg">
          {!selectedNode ? (
            <p className="font-body text-body-sm text-on-surface-muted">
              Selecciona un nodo del grafo para inspeccionar su posición.
            </p>
          ) : (
            <>
              <div className="flex items-center justify-between gap-sm">
                <span className="font-title text-title-md text-on-surface-card">
                  Profundidad {selectedNode.depth} · {selectedNode.userTurn ? 'Tu turno' : 'Turno rival'}
                </span>
                {selectedRep?.editable && (
                  <span className="px-sm py-0.5 rounded-full bg-primary-container text-on-primary-container text-label-sm">
                    Editable
                  </span>
                )}
              </div>

              {selectedNode.transposition && (
                <div className="rounded-md bg-warning-container/70 border border-warning/40 p-md flex flex-col gap-xs">
                  <strong className="font-label text-label-md text-on-warning-container">
                    ⇄ Esta posición también se alcanza vía:
                  </strong>
                  <ul className="m-0 pl-4 flex flex-col gap-1 font-mono text-mono-sm text-on-warning-container">
                    {selectedNode.transpositionPaths.map((p, idx) => (
                      <li key={idx}>{p.formattedLine}</li>
                    ))}
                  </ul>
                </div>
              )}

              <div className="mx-auto rounded-md overflow-hidden border border-border-hover" style={{ width: '320px', maxWidth: '100%' }}>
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
                <div className="flex items-center justify-between gap-sm bg-surface-input border border-border-subtle rounded-md px-md py-xs">
                  <span className="font-label text-label-md text-on-surface-muted">
                    Arrastra pieza para añadir como:
                  </span>
                  <select
                    value={pendingRole}
                    onChange={(e) => setPendingRole(e.target.value as MoveRole)}
                    className="rounded bg-surface-card border border-border-subtle text-on-surface-input font-label text-label-sm py-1 px-sm"
                  >
                    <option value="MAINLINE">Principal</option>
                    <option value="ALTERNATIVE">Alternativa</option>
                    <option value="TRAP">Trampa</option>
                  </select>
                </div>
              )}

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

              <div className="flex flex-col gap-sm">
                <h3 className="font-label text-label-lg text-on-surface-card">
                  Jugadas salientes ({outgoingEdges.length})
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
                        className="flex flex-col gap-xs bg-surface-input border border-border-subtle rounded-md p-sm"
                      >
                        <div className="flex items-center justify-between gap-sm">
                          <div className="flex items-center gap-sm">
                            <span className="font-mono text-mono-md font-bold text-on-surface-card">
                              {edge.moveSan}
                              {formatNags(edge.nags)}
                            </span>
                            <span className={`px-sm py-0.5 rounded border text-label-sm ${roleBadgeClasses(edge.moveRole)}`}>
                              {roleLabel(edge.moveRole)}
                            </span>
                          </div>

                          <div className="flex items-center gap-xs">
                            <button
                              type="button"
                              onClick={() => setSelectedNodeId(edge.toNodeId)}
                              className="px-sm py-0.5 rounded bg-surface-elevated border border-border-subtle text-label-sm text-on-surface-elevated cursor-pointer"
                            >
                              Ir →
                            </button>

                            {selectedRep?.editable && (
                              <>
                                <select
                                  value={edge.moveRole}
                                  onChange={(e) => handleChangeEdgeRole(edge.id, e.target.value as MoveRole)}
                                  className="rounded bg-surface-card border border-border-subtle text-label-sm text-on-surface-muted py-0.5 px-1"
                                  aria-label="Cambiar rol"
                                >
                                  <option value="MAINLINE">Principal</option>
                                  <option value="ALTERNATIVE">Alternativa</option>
                                  <option value="TRAP">Trampa</option>
                                </select>
                                <button
                                  type="button"
                                  onClick={() => handleArchiveEdge(edge.id)}
                                  className="px-sm py-0.5 rounded bg-error-container/70 text-on-error-container text-label-sm cursor-pointer"
                                  title="Archivar arista"
                                >
                                  Archivar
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
        </aside>
      </div>
    </main>
  );
}
import type {
  AcceptedMove,
  AttemptResponse,
  FsrsRating,
  GameDetailResponse,
  GameSummaryDto,
  GraphEdgeDto,
  ImportMode,
  ImportReportResponse,
  MoveRole,
  PlayerSide,
  RepertoireGraphResponse,
  RepertoireSummary,
  SampleGameDto,
  SystemCapabilities,
  TrainingQueueResponse,
} from './types';

export class ApiError extends Error {
  readonly status: number;
  readonly errorCode?: string;
  readonly errors?: string[];

  constructor(message: string, status: number, errorCode?: string, errors?: string[]) {
    super(message);
    this.status = status;
    this.errorCode = errorCode;
    this.errors = errors;
  }
}

async function handleResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    let message = `Error HTTP ${response.status}`;
    let errorCode: string | undefined;
    let errors: string[] | undefined;
    try {
      const problem = (await response.json()) as {
        detail?: string;
        title?: string;
        errorCode?: string;
        errors?: string[];
      };
      message = problem.detail ?? problem.title ?? message;
      errorCode = problem.errorCode;
      errors = problem.errors;
    } catch {
      // mantiene mensaje genérico
    }
    throw new ApiError(message, response.status, errorCode, errors);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, {
    headers: {
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
    ...init,
  });
  return handleResponse<T>(response);
}

export const api = {
  getCapabilities: () => request<SystemCapabilities>('/api/v1/system/capabilities'),

  getSampleGames: () => request<SampleGameDto[]>('/api/v1/games/samples'),

  importGame: (pgn: string, userSide: PlayerSide, repertoireId?: string | null) =>
    request<GameDetailResponse>('/api/v1/games/import', {
      method: 'POST',
      body: JSON.stringify({
        pgn,
        userSide,
        ...(repertoireId ? { repertoireId } : {}),
      }),
    }),

  listGames: () => request<GameSummaryDto[]>('/api/v1/games'),

  getGame: (id: string) => request<GameDetailResponse>(`/api/v1/games/${id}`),

  getQueue: () => request<TrainingQueueResponse>('/api/v1/training/queue'),

  pullUpcoming: () =>
    request<TrainingQueueResponse>('/api/v1/training/queue/pull-upcoming', {
      method: 'POST',
    }),

  submitAttempt: (
    exerciseId: string,
    payload: {
      moveUci: string;
      durationMs: number;
      hintsUsed: number;
      requestedRating: FsrsRating | null;
    }
  ) =>
    request<AttemptResponse>(`/api/v1/training/exercises/${exerciseId}/attempt`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  addAcceptedMove: (
    exerciseId: string,
    payload: {
      moveUci: string;
      acceptanceType: 'ALTERNATIVE' | 'ENGINE_EQUAL';
      explanation?: string;
    }
  ) =>
    request<AcceptedMove[]>(`/api/v1/training/exercises/${exerciseId}/accepted-moves`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  listRepertoires: () => request<RepertoireSummary[]>('/api/v1/repertoires'),

  createRepertoire: (payload: {
    name: string;
    playerSide: PlayerSide;
    description?: string;
  }) =>
    request<RepertoireSummary>('/api/v1/repertoires', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  getRepertoireGraph: (id: string, maxDepth?: number) =>
    request<RepertoireGraphResponse>(
      `/api/v1/repertoires/${id}/graph${maxDepth !== undefined ? `?maxDepth=${maxDepth}` : ''}`
    ),

  importRepertoirePgn: (
    id: string,
    payload: { pgn: string; mode: ImportMode; overwriteText: boolean; filename?: string }
  ) =>
    request<ImportReportResponse>(`/api/v1/repertoires/${id}/import-pgn`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  importRepertoirePgnFile: async (
    id: string,
    file: File,
    mode: ImportMode,
    overwriteText: boolean
  ): Promise<ImportReportResponse> => {
    const form = new FormData();
    form.append('file', file);
    form.append('mode', mode);
    form.append('overwriteText', String(overwriteText));
    const response = await fetch(`/api/v1/repertoires/${id}/import-pgn`, {
      method: 'POST',
      body: form,
    });
    return handleResponse<ImportReportResponse>(response);
  },

  addEdge: (
    repertoireId: string,
    payload: {
      fromNodeId: string;
      toNodeId?: string;
      moveUci: string;
      moveRole?: MoveRole;
      explanation?: string;
    }
  ) =>
    request<GraphEdgeDto>(`/api/v1/repertoires/${repertoireId}/edges`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  updateEdge: (
    edgeId: string,
    payload: { moveRole?: MoveRole; priority?: number; explanation?: string }
  ) =>
    request<GraphEdgeDto>(`/api/v1/edges/${edgeId}`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    }),

  archiveEdge: (edgeId: string) =>
    request<void>(`/api/v1/edges/${edgeId}`, {
      method: 'DELETE',
    }),
};
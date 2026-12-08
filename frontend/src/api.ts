import type {
  AttemptResponse,
  FsrsRating,
  GameDetailResponse,
  GameSummaryDto,
  PlayerSide,
  SampleGameDto,
  SystemCapabilities,
  TrainingQueueResponse,
} from './types';

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, {
    headers: {
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
    ...init,
  });

  if (!response.ok) {
    let message = `Error HTTP ${response.status}`;
    try {
      const problem = (await response.json()) as { detail?: string; title?: string };
      message = problem.detail ?? problem.title ?? message;
    } catch {
      // mantiene mensaje genérico
    }
    throw new Error(message);
  }

  return (await response.json()) as T;
}

export const api = {
  getCapabilities: () => request<SystemCapabilities>('/api/v1/system/capabilities'),

  getSampleGames: () => request<SampleGameDto[]>('/api/v1/games/samples'),

  importGame: (pgn: string, userSide: PlayerSide) =>
    request<GameDetailResponse>('/api/v1/games/import', {
      method: 'POST',
      body: JSON.stringify({ pgn, userSide }),
    }),

  listGames: () => request<GameSummaryDto[]>('/api/v1/games'),

  getGame: (id: string) => request<GameDetailResponse>(`/api/v1/games/${id}`),

  getQueue: () => request<TrainingQueueResponse>('/api/v1/training/queue'),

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
  pullUpcoming: () =>
    request<TrainingQueueResponse>('/api/v1/training/queue/pull-upcoming', {
      method: 'POST',
    }),
};
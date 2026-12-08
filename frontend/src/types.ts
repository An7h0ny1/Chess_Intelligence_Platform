export type PlayerSide = 'WHITE' | 'BLACK';
export type FsrsRating = 'AGAIN' | 'HARD' | 'GOOD' | 'EASY';
export type DeviationSeverity = 'BOOK_ALTERNATIVE' | 'INACCURACY' | 'MISTAKE' | 'BLUNDER';

export interface SystemCapabilities {
  status: string;
  database: {
    connected: boolean;
    product: string;
    version: string | null;
    error: string | null;
  };
  stockfish: {
    available: boolean;
    name: string | null;
    configuredPath: string | null;
    error: string | null;
  };
  timestamp: string;
}

export interface AcceptedMove {
  moveUci: string;
  moveSan: string;
  moveRole: string;
  explanation: string | null;
}

export interface DeviationDto {
  id: string;
  plyNumber: number;
  repertoireNodeId: string;
  fenBefore: string;
  expectedMoves: AcceptedMove[];
  playedMoveUci: string;
  playedMoveSan: string;
  engineBestUci: string;
  evalBeforeCp: number;
  evalAfterCp: number;
  centipawnLoss: number;
  severity: DeviationSeverity;
  remediationCardId: string | null;
}

export interface GameDetailResponse {
  id: string;
  duplicate: boolean;
  whitePlayer: string;
  blackPlayer: string;
  result: string;
  userSide: PlayerSide;
  pgnText: string;
  createdAt: string;
  deviation: DeviationDto | null;
}

export interface GameSummaryDto {
  id: string;
  whitePlayer: string;
  blackPlayer: string;
  result: string;
  userSide: PlayerSide;
  createdAt: string;
  severity: DeviationSeverity | null;
  centipawnLoss: number | null;
  playedMoveSan: string | null;
  plyNumber: number | null;
  hasRemediation: boolean;
}

export interface SampleGameDto {
  id: string;
  title: string;
  description: string;
  userSide: PlayerSide;
  pgn: string;
}

export interface QueueCardDto {
  learningCardId: string;
  exerciseId: string;
  repertoireNodeId: string;
  repertoireName: string;
  playerSide: PlayerSide;
  fen: string;
  acceptedMoveUcis: string[];
  fsrsState: string;
  originType: 'REPERTOIRE' | 'GAME_DIAGNOSTIC';
  priorityBoost: number;
  dueAt: string;
}

export interface TrainingQueueResponse {
  totalDue: number;
  cards: QueueCardDto[];
}

export interface AttemptResponse {
  learningCardId: string;
  exerciseId: string;
  wasAccepted: boolean;
  appliedRating: FsrsRating;
  submittedMoveUci: string;
  submittedMoveSan: string;
  acceptedMoves: AcceptedMove[];
  explanation: string | null;
  newState: string;
  nextDueAt: string;
  retrievability: number;
}
export type PlayerSide = 'WHITE' | 'BLACK';
export type FsrsRating = 'AGAIN' | 'HARD' | 'GOOD' | 'EASY';
export type DeviationSeverity = 'BOOK_ALTERNATIVE' | 'INACCURACY' | 'MISTAKE' | 'BLUNDER';
export type MoveRole = 'MAINLINE' | 'ALTERNATIVE' | 'TRAP';
export type ImportMode = 'MERGE' | 'REPLACE';
export type FeedbackKind = 'OPTIMAL' | 'VALID_ALTERNATIVE' | 'OFF_BOOK_PLAYABLE' | 'TACTICAL_ERROR';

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
  repertoireEditable: boolean;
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
  feedbackKind: FeedbackKind;
  appliedRating: FsrsRating;
  submittedMoveUci: string;
  submittedMoveSan: string;
  centipawnLoss: number | null;
  engineBestSan: string | null;
  repertoireEditable: boolean;
  acceptedMoves: AcceptedMove[];
  explanation: string | null;
  newState: string;
  nextDueAt: string;
  retrievability: number;
}

export interface RepertoireSummary {
  id: string;
  name: string;
  description: string | null;
  playerSide: PlayerSide;
  contentVersion: number;
  editable: boolean;
  nodeCount: number;
  edgeCount: number;
  createdAt: string;
}

export interface TranspositionPathDto {
  movesSan: string[];
  formattedLine: string;
}

export interface TranspositionDto {
  nodeId: string;
  positionKey: string;
  canonicalFen: string;
  arrivals: TranspositionPathDto[];
}

export interface GraphNodeDto {
  id: string;
  positionId: string;
  positionKey: string;
  canonicalFen: string;
  userTurn: boolean;
  root: boolean;
  depth: number;
  title: string | null;
  explanation: string | null;
  learningObjective: string | null;
  transposition: boolean;
  transpositionPaths: TranspositionPathDto[];
}

export interface GraphEdgeDto {
  id: string;
  fromNodeId: string;
  toNodeId: string;
  moveUci: string;
  moveSan: string;
  moveRole: MoveRole;
  priority: number;
  nags: string[];
  explanation: string | null;
}

export interface RepertoireGraphResponse {
  repertoireId: string;
  name: string;
  playerSide: PlayerSide;
  contentVersion: number;
  rootNodeId: string | null;
  nodes: GraphNodeDto[];
  edges: GraphEdgeDto[];
  transpositions: TranspositionDto[];
}

export interface ImportReportResponse {
  importId: string;
  repertoireId: string;
  mode: ImportMode;
  status: 'SUCCESS' | 'FAILED';
  contentVersion: number;
  nodesCreated: number;
  edgesCreated: number;
  edgesArchived: number;
  warnings: string[];
}
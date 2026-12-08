export type Role = 'ADMIN' | 'FLEET_MANAGER' | 'DISPATCHER' | 'DRIVER';

export type TripStatus = 'ASSIGNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

export type VehicleStatus = 'AVAILABLE' | 'ON_TRIP' | 'MAINTENANCE';

export type MaintenanceStatus =
  | 'SCHEDULED'
  | 'IN_PROGRESS'
  | 'COMPLETED'
  | 'CANCELLED';

export type TripIssueCategory =
  | 'VEHICLE_BREAKDOWN'
  | 'TRAFFIC_DELAY'
  | 'ROUTE_BLOCKED'
  | 'CARGO_DAMAGE'
  | 'CUSTOMER_UNAVAILABLE'
  | 'OTHER';

export type TripIssueSeverity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';

export type TripIssueStatus = 'OPEN' | 'ACKNOWLEDGED' | 'RESOLVED';

export interface FieldValidationError {
  field: string;
  message: string;
}

export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  code: string;
  message: string;
  path?: string | null;
  fieldErrors?: FieldValidationError[] | null;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface LoginResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  role: Role;
  username: string;
}

export interface RefreshTokenRequest {
  refreshToken: string;
}

export interface LogoutRequest {
  refreshToken?: string;
  allDevices?: boolean;
}

export interface WsTicketResponse {
  ticket: string;
  expiresIn: number;
}

export interface MeResponse {
  username: string;
  role: Role;
}

export interface DashboardSummary {
  activeTrips: number;
  assignedTrips: number;
  completedTrips: number;
  totalTrips: number;
  activeDrivers: number;
  activeVehicles: number;
  availableVehicles: number;
}

export interface TripResponse {
  id: number;
  code: string;
  origin: string;
  destination: string;
  vehiclePlate: string;
  driverUsername: string;
  status: TripStatus;
  etaMinutes: number;
  startedAt: string | null;
  completedAt: string | null;
  latitude: number | null;
  longitude: number | null;
  lastLocationAt: string | null;
  trackingToken?: string | null;
  trackingTokenExpiresAt?: string | null;
}

export interface CreateTripRequest {
  origin: string;
  destination: string;
  vehiclePlate: string;
  driverUsername: string;
  etaMinutes?: number | null;
}

export interface AssignTripRequest {
  driverUsername: string;
}

export interface CancelTripRequest {
  reason?: string | null;
}

export interface TripLocationResponse {
  latitude: number;
  longitude: number;
  recordedAt: string;
}

export interface TripRouteResponse {
  tripId: number;
  tripCode: string;
  status: TripStatus;
  pointCount: number;
  totalDistanceMeters: number;
  startedAt: string | null;
  completedAt: string | null;
  coordinates: [number, number][];
  points: TripLocationResponse[];
}

export interface TripPodResponse {
  id: number;
  tripId: number;
  driverUsername: string;
  recipientName: string;
  notes: string | null;
  hasPhoto: boolean;
  photoUrl: string | null;
  photoContentType: string | null;
  photoSizeBytes: number | null;
  latitude: number | null;
  longitude: number | null;
  submittedBy: string;
  submittedAt: string;
  verification?: PodVerificationResponse | null;
}

export interface TripIssueResponse {
  id: number;
  tripId: number;
  tripCode: string;
  driverUsername: string;
  category: TripIssueCategory;
  severity: TripIssueSeverity;
  status: TripIssueStatus;
  description: string;
  latitude: number | null;
  longitude: number | null;
  reportedBy: string;
  reportedAt: string;
  resolutionNote: string | null;
  resolvedBy: string | null;
  resolvedAt: string | null;
}

export interface UpdateTripIssueRequest {
  status: TripIssueStatus;
  resolutionNote?: string | null;
}

export interface TripExportFilter {
  status?: TripStatus;
  driverUsername?: string;
  vehiclePlate?: string;
  from?: string;
  to?: string;
}

export interface VehicleResponse {
  id: number;
  plateNumber: string;
  model: string;
  type: string;
  status: VehicleStatus;
  lastMaintenanceAt: string | null;
  nextMaintenanceAt: string | null;
  maintenanceNotes: string | null;
}

export interface VehicleRequest {
  plateNumber: string;
  model: string;
  type: string;
  status?: VehicleStatus;
}

export interface VehicleMaintenanceResponse {
  id: number;
  vehicleId: number;
  plateNumber: string;
  title: string;
  description: string | null;
  status: MaintenanceStatus;
  scheduledAt: string;
  completedAt: string | null;
  createdBy: string;
  createdAt: string;
}

export interface CreateMaintenanceRequest {
  title: string;
  description?: string | null;
  scheduledAt: string;
  status?: MaintenanceStatus;
}

export interface UpdateMaintenanceRequest {
  status: MaintenanceStatus;
  description?: string | null;
}

export interface AuditLogResponse {
  id: number;
  actorUsername: string;
  actorRole: string | null;
  action: string;
  entityType: string;
  entityId: string | null;
  details: string | null;
  ipAddress: string | null;
  createdAt: string;
  prevHash?: string | null;
  entryHash?: string | null;
  criticalEvent?: boolean;
}

export interface AuditChainVerificationResponse {
  valid: boolean;
  totalRecordsChecked: number;
  verifiedAt: string;
  firstBrokenRecordId: number | null;
  latestEntryHash: string | null;
  failureReason?: string | null;
}

export interface AuditLogFilter {
  actorUsername?: string;
  action?: string;
  entityType?: string;
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

export interface UserResponse {
  id: number;
  username: string;
  role: Role;
  enabled: boolean;
}

export interface CreateUserRequest {
  username: string;
  password: string;
  role: Role;
  enabled?: boolean;
}

export interface DriverSummary {
  username: string;
  role: Role;
  enabled: boolean;
}

export type CargoType = 'STANDARD' | 'COLD_CHAIN';

export type SimVehicleStatus =
  | 'ACTIVE'
  | 'REROUTED'
  | 'BROKEN_DOWN'
  | 'RESCUE_EN_ROUTE'
  | 'STALE'
  | 'IDLE';

export type HazardType = 'FLOOD' | 'ROADBLOCK';

export interface HazardZone {
  id: string;
  label: string;
  type: HazardType;
  centerLat: number;
  centerLng: number;
  radiusMeters: number;
  polygon: [number, number][];
  createdAt: string;
  affectedVehicleIds: string[];
}

export interface SimVehicleSnapshot {
  id: string;
  tripCode: string;
  vehiclePlate: string;
  corridor: string;
  origin: string;
  destination: string;
  cargoType: CargoType;
  capacityKg: number;
  cargoWeightKg: number;
  status: SimVehicleStatus;
  latitude: number;
  longitude: number;
  bearing: number;
  speedKmh: number;
  etaMinutes: number;
  progressPercent: number;
  routeCoordinates: [number, number][];
  rescueForVehicleId?: string | null;
  deadzoneRemainingSeconds?: number | null;
  cargoTempCelsius?: number | null;
  doorOpen?: boolean;
  fuelPercent?: number;
  lastUpdatedAt: string;
}

export interface SimulatorStats {
  totalVehicles: number;
  activeVehicles: number;
  coldChainVehicles: number;
  reroutedVehicles: number;
  brokenDownVehicles: number;
  rescueVehicles: number;
  staleVehicles: number;
  idleVehicles: number;
  bufferedPingsPending: number;
  batchesFlushed: number;
}

export interface SimulatorStateResponse {
  running: boolean;
  tickNumber: number;
  vehicleCount: number;
  vehicles: SimVehicleSnapshot[];
  hazards: HazardZone[];
  stats: SimulatorStats;
}

export interface SimulatorTickEvent {
  running: boolean;
  tickNumber: number;
  timestamp: string;
  vehicles: SimVehicleSnapshot[];
  hazards: HazardZone[];
  stats: SimulatorStats;
}

export interface HazardRequest {
  label: string;
  type: HazardType;
  latitude: number;
  longitude: number;
  radiusMeters: number;
  polygon?: [number, number][];
}

export interface ReroutedTripSummary {
  vehicleId: string;
  tripCode: string;
  previousEtaMinutes: number;
  newEtaMinutes: number;
  detourDistanceKm: number;
  routingSource: string;
}

export interface HazardRerouteEvent {
  hazard: HazardZone;
  affectedCount: number;
  reroutedTrips: ReroutedTripSummary[];
  timestamp: string;
}

export interface BreakdownRequest {
  vehicleId?: string;
  reason?: string;
}

export interface RescueDispatchedEvent {
  brokenVehicleId: string;
  brokenTripCode: string;
  reason: string;
  rescueVehicleId: string;
  rescueVehiclePlate: string;
  rescueCapacityKg: number;
  cargoWeightKg: number;
  cargoType: CargoType;
  distanceToBreakdownKm: number;
  rescueEtaMinutes: number;
  handoffTripCode: string;
  breakdownLat: number;
  breakdownLng: number;
  timestamp: string;
}

export interface DeadzoneRequest {
  vehicleId?: string;
  durationSeconds?: number;
}

export interface DeadzoneStartedResponse {
  vehicleId: string;
  tripCode: string;
  durationSeconds: number;
  status: SimVehicleStatus;
  startedAt: string;
  expectedSyncAt: string;
}

export interface DeadzoneSyncedEvent {
  vehicleId: string;
  tripCode: string;
  bufferedPointsCount: number;
  uniqueSyncedCount: number;
  duplicatesIgnored: number;
  trajectory: [number, number][];
  syncedAt: string;
}

export interface PublicTrackingMilestone {
  step: string;
  label: string;
  status: 'COMPLETED' | 'CURRENT' | 'UPCOMING';
  timestamp: string | null;
}

export interface PublicPodSummary {
  recipientName: string;
  submittedAt: string;
  hasPhoto: boolean;
  photoUrl: string | null;
}

export interface PublicTrackingResponse {
  tripCode: string;
  origin: string;
  destination: string;
  status: TripStatus;
  etaMinutes: number;
  progressPercent: number;
  startedAt: string | null;
  completedAt: string | null;
  latitude: number | null;
  longitude: number | null;
  lastLocationAt: string | null;
  routeCoordinates: [number, number][];
  timeline: PublicTrackingMilestone[];
  pod: PublicPodSummary | null;
  expiresAt: string | null;
}

export type GeoLockStatus = 'PASS' | 'OUT_OF_GEOFENCE' | 'UNAVAILABLE';
export type PodAiStatus = 'VERIFIED' | 'NEEDS_REVIEW' | 'REJECTED';
export type PodAuditProvider = 'GEMINI' | 'HEURISTIC';

export interface PodVerificationResponse {
  id: number;
  tripId: number | null;
  podId: number | null;
  bridgeSessionId: string | null;
  recipientName: string | null;
  driverUsername: string;
  geoDistanceMeters: number | null;
  geoLockStatus: GeoLockStatus;
  geoLockThresholdMeters: number;
  captureSource: string;
  integrityPassed: boolean;
  integrityNotes: string | null;
  aiConfidence: number;
  aiStatus: PodAiStatus;
  extractedWaybill: string | null;
  aiSummary: string;
  auditProvider: PodAuditProvider;
  photoContentType: string | null;
  photoSizeBytes: number | null;
  latitude: number | null;
  longitude: number | null;
  auditedAt: string;
}

export type DriverBridgeStatus = 'WAITING' | 'CONNECTED' | 'STREAMING' | 'DISCONNECTED';

export interface PairPhoneRequest {
  tripId?: number | null;
  driverLabel?: string;
  vehiclePlate?: string;
  destinationName?: string;
  destinationLat?: number;
  destinationLng?: number;
}

export interface PairPhoneResponse {
  sessionId: string;
  token: string;
  pairingPath: string;
  driverLabel: string;
  vehiclePlate: string;
  tripId: number | null;
  tripCode: string | null;
  destinationName: string;
  destinationLat: number;
  destinationLng: number;
  status: DriverBridgeStatus;
  createdAt: string;
  expiresAt: string;
}

export interface DriverBridgeSessionSnapshot {
  sessionId: string;
  driverLabel: string;
  vehiclePlate: string;
  tripId: number | null;
  tripCode: string | null;
  destinationName: string;
  destinationLat: number;
  destinationLng: number;
  status: DriverBridgeStatus;
  connectedAt: string | null;
  lastPingAt: string | null;
  latitude: number | null;
  longitude: number | null;
  heading: number | null;
  speedKmh: number | null;
  accuracyMeters: number | null;
  pingCount: number;
  expiresAt: string;
  latestPodVerification?: PodVerificationResponse | null;
}

export interface DriverBridgeTelemetryRequest {
  latitude: number;
  longitude: number;
  heading?: number | null;
  speedKmh?: number | null;
  accuracyMeters?: number | null;
  idempotencyKey?: string;
  capturedAt?: string;
  cargoTempCelsius?: number | null;
  doorOpen?: boolean | null;
  fuelPercent?: number | null;
}

export interface DriverBridgeTelemetryAck {
  sessionId: string;
  acceptedCount: number;
  duplicatesIgnored: number;
  status: DriverBridgeStatus;
  serverTimestamp: string;
}

export type GeofenceZoneType = 'WAREHOUSE' | 'HUB' | 'RESTRICTED' | 'COLD_STORAGE';
export type GeofenceEventType = 'ENTER' | 'EXIT';

export interface GeofenceResponse {
  id: number;
  name: string;
  zoneType: GeofenceZoneType;
  active: boolean;
  polygon: [number, number][];
  centerLat: number;
  centerLng: number;
  createdBy: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateGeofenceRequest {
  name: string;
  zoneType: GeofenceZoneType;
  polygon: [number, number][];
  active?: boolean;
}

export interface GeofenceEventResponse {
  id: number;
  geofenceId: number;
  geofenceName: string;
  zoneType: GeofenceZoneType;
  subjectId: string;
  vehiclePlate: string | null;
  tripCode: string | null;
  eventType: GeofenceEventType;
  dwellSeconds: number | null;
  latitude: number;
  longitude: number;
  occurredAt: string;
}

export interface NearestGeofenceRecommendation {
  geofenceId: number;
  name: string;
  zoneType: GeofenceZoneType;
  distanceKm: number;
  centerLat: number;
  centerLng: number;
}

export type ColdChainAlertType = 'THERMAL_EXCURSION' | 'CARGO_THEFT_RISK';
export type ColdChainAlertSeverity = 'WARNING' | 'CRITICAL';

export interface ColdChainAlertEvent {
  id: string;
  type: ColdChainAlertType;
  severity: ColdChainAlertSeverity;
  subjectId: string;
  vehiclePlate: string;
  tripCode: string | null;
  latitude: number;
  longitude: number;
  cargoTempCelsius: number | null;
  doorOpen: boolean;
  fuelPercent: number | null;
  timeToSpoilageMinutes: number | null;
  recommendedColdStorage: NearestGeofenceRecommendation | null;
  message: string;
  acknowledged: boolean;
  occurredAt: string;
}

export interface ThermalSpikeRequest {
  vehicleId?: string;
  targetTempCelsius?: number;
}

export interface DoorBreachRequest {
  vehicleId?: string;
}

export type AiDispatchProvider = 'GEMINI_FUNCTION_CALLING' | 'LOCAL_FALLBACK';
export type AiToolStatus = 'SUCCESS' | 'ERROR';

export interface AiDispatchCommandRequest {
  command: string;
  locale?: 'id-ID' | 'en-US';
}

export interface ExecutionTraceStep {
  stepIndex: number;
  toolName: string;
  category: string;
  arguments: Record<string, unknown>;
  durationMs: number;
  status: AiToolStatus;
  outcomeSummary: string;
  resultData?: Record<string, unknown>;
}

export interface AiMapMutation {
  focusLatitude: number | null;
  focusLongitude: number | null;
  focusZoom: number | null;
  focusLabel: string | null;
  highlightedVehicleIds: string[];
  highlightedHazardId: string | null;
}

export interface DelayNotificationDraft {
  tripCode: string;
  vehicleId: string;
  vehiclePlate: string;
  destination: string;
  status: string;
  estimatedDelayMinutes: number;
  channel: string;
  message: string;
}

export interface AiDispatchCommandResponse {
  commandId: string;
  command: string;
  locale: string;
  provider: AiDispatchProvider;
  fallbackReason: string | null;
  summary: string;
  totalDurationMs: number;
  executionTrace: ExecutionTraceStep[];
  mapMutation: AiMapMutation;
  delayNotificationDrafts: DelayNotificationDraft[];
  simulatorState: SimulatorStateResponse | null;
  executedAt: string;
}

export type ReplayAnomalySeverity = 'INFO' | 'WARNING' | 'CRITICAL';

export interface ReplayVehicleSnapshot {
  id: string;
  tripCode: string;
  vehiclePlate: string;
  corridor: string;
  cargoType: CargoType;
  status: SimVehicleStatus;
  latitude: number;
  longitude: number;
  bearing: number;
  speedKmh: number;
  etaMinutes: number;
  progressPercent: number;
  cargoTempCelsius: number | null;
  doorOpen: boolean;
  fuelPercent: number | null;
  source: 'SIMULATOR' | 'DATABASE' | string;
}

export interface ReplayAnomalyMarker {
  id: string;
  bucketIndex: number;
  timestamp: string;
  type: string;
  severity: ReplayAnomalySeverity;
  label: string;
  vehicleId: string | null;
  latitude: number;
  longitude: number;
}

export interface ReplayBucketMetrics {
  activeVehicles: number;
  averageSpeedKmh: number;
  coldChainCount: number;
  averageCargoTempCelsius: number | null;
  anomalyCount: number;
}

export interface ReplayBucketSnapshot {
  bucketIndex: number;
  timestamp: string;
  vehicles: ReplayVehicleSnapshot[];
  hazards: HazardZone[];
  anomalies: ReplayAnomalyMarker[];
  metrics: ReplayBucketMetrics;
}

export interface FleetReplayResponse {
  from: string;
  to: string;
  bucketIntervalSeconds: number;
  totalBuckets: number;
  totalVehiclesTracked: number;
  totalAnomalies: number;
  buckets: ReplayBucketSnapshot[];
  anomalies: ReplayAnomalyMarker[];
}

export type XrayStageStatus = 'ACTIVE' | 'IDLE' | 'PRESSURE';

export interface XrayPipelineStage {
  id: string;
  label: string;
  status: XrayStageStatus;
  metric: string;
  detail: string;
}

export interface XrayMetricsSnapshot {
  timestamp: string;
  pingsReceivedTotal: number;
  pingsPerSecond: number;
  dbBatchesWrittenTotal: number;
  dbCompressionRatio: number;
  bufferDepth: number;
  bufferCapacity: number;
  flushIntervalSeconds: number;
  lastFlushBatchSize: number;
  lastFlushAt: string | null;
  droppedPingsTotal: number;
  activeWsSessions: number;
  apiLatencyP95Ms: number;
  apiLatencyP50Ms: number;
  jvmHeapUsedMb: number;
  jvmHeapMaxMb: number;
  jvmHeapUsagePercent: number;
  simulatorRunning: boolean;
  activeSimVehicles: number;
  pipelineStages: XrayPipelineStage[];
}

export interface BurstTestResponse {
  vehicleCount: number;
  pingsEnqueued: number;
  batchesFlushed: number;
  bufferDepthAfter: number;
  dbCompressionRatio: number;
  elapsedMs: number;
  triggeredAt: string;
  summary: string;
}

export interface DriverSafetyScoreResponse {
  driverUsername: string;
  safetyScore: number;
  rating: 'EXCELLENT' | 'GOOD' | 'CAUTION' | 'AT_RISK' | string;
  harshBrakingCount: number;
  rapidAccelerationCount: number;
  overspeedCount: number;
  totalTelemetryPings: number;
  lastEventAt: string | null;
  updatedAt: string;
}

export type OpsWebSocketEvent =
  | { type: 'trip.created'; data: TripResponse }
  | { type: 'trip.assigned'; data: TripResponse }
  | { type: 'trip.started'; data: TripResponse }
  | { type: 'trip.completed'; data: TripResponse }
  | { type: 'trip.cancelled'; data: TripResponse }
  | { type: 'trip.location'; data: TripResponse }
  | { type: 'trip.pod'; data: TripPodResponse }
  | { type: 'trip.issue.reported'; data: TripIssueResponse }
  | { type: 'trip.issue.updated'; data: TripIssueResponse }
  | { type: 'vehicle.status'; data: VehicleResponse }
  | { type: 'vehicle.maintenance'; data: VehicleMaintenanceResponse }
  | { type: 'simulator.tick'; data: SimulatorTickEvent }
  | { type: 'HAZARD_REROUTE'; data: HazardRerouteEvent }
  | { type: 'RESCUE_DISPATCHED'; data: RescueDispatchedEvent }
  | { type: 'DEADZONE_SYNCED'; data: DeadzoneSyncedEvent }
  | { type: 'DRIVER_BRIDGE_CONNECTED'; data: DriverBridgeSessionSnapshot }
  | { type: 'DRIVER_BRIDGE_TELEMETRY'; data: DriverBridgeSessionSnapshot }
  | { type: 'DRIVER_BRIDGE_DISCONNECTED'; data: DriverBridgeSessionSnapshot }
  | { type: 'POD_AUDITED'; data: PodVerificationResponse }
  | { type: 'GEOFENCE_ENTER'; data: GeofenceEventResponse }
  | { type: 'GEOFENCE_EXIT'; data: GeofenceEventResponse }
  | { type: 'THERMAL_EXCURSION'; data: ColdChainAlertEvent }
  | { type: 'CARGO_THEFT_RISK'; data: ColdChainAlertEvent }
  | { type: 'AI_DISPATCH_EXECUTED'; data: AiDispatchCommandResponse }
  | { type: 'driver.safety.updated'; data: DriverSafetyScoreResponse }
  | { type: 'xray.burst.completed'; data: BurstTestResponse };

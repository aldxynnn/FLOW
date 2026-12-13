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
  | { type: 'POD_AUDITED'; data: PodVerificationResponse }
  | { type: 'GEOFENCE_ENTER'; data: GeofenceEventResponse }
  | { type: 'GEOFENCE_EXIT'; data: GeofenceEventResponse }
  | { type: 'THERMAL_EXCURSION'; data: ColdChainAlertEvent }
  | { type: 'CARGO_THEFT_RISK'; data: ColdChainAlertEvent }
  | { type: 'driver.safety.updated'; data: DriverSafetyScoreResponse };

export type VideoProfileId = 'LOW' | 'STANDARD' | 'HIGH';

export interface VideoProfileSpec {
  id: VideoProfileId;
  label: string;
  width: number;
  height: number;
  targetFps: number;
  targetKbps: number;
}

export const VIDEO_PROFILES: Record<VideoProfileId, VideoProfileSpec> = {
  LOW: {
    id: 'LOW',
    label: 'Low (640×480)',
    width: 640,
    height: 480,
    targetFps: 24,
    targetKbps: 900,
  },
  STANDARD: {
    id: 'STANDARD',
    label: 'Standard (1280×720)',
    width: 1280,
    height: 720,
    targetFps: 30,
    targetKbps: 2200,
  },
  HIGH: {
    id: 'HIGH',
    label: 'High (1920×1080)',
    width: 1920,
    height: 1080,
    targetFps: 30,
    targetKbps: 4500,
  },
};

export type ConnectionMethod = 'Wi-Fi Direct (P2P)' | 'Local Wi-Fi / Hotspot' | 'BLE + Local IP';

export interface GbzSettings {
  defaultCamera: 'REAR' | 'FRONT';
  defaultProfile: VideoProfileId;
  defaultFps: 20 | 24 | 30;
  preferredMethod: ConnectionMethod;
  autoReconnect: boolean;
  batterySavingMode: boolean;
  lowBandwidthMode: boolean;
  soundAndVibration: boolean;
  theme: 'dark' | 'light';
  allowRemoteCameraSwitch: boolean;
}

export interface PairedDeviceRecord {
  id: string;
  name: string;
  method: ConnectionMethod;
  endpoint: string;
  lastConnected: string;
}

export interface HistoryRecord {
  id: string;
  peerName: string;
  role: 'CAMERA' | 'VIEWER';
  method: ConnectionMethod;
  durationSec: number;
  avgLatencyMs: number;
  outcome: string;
  timestamp: string;
}

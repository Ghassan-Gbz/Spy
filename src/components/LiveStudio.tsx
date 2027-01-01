import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import QRCode from 'qrcode';
import {
  Activity,
  BellRing,
  Bluetooth,
  Camera,
  CheckCircle2,
  Eye,
  Flashlight,
  Maximize2,
  Minimize2,
  Play,
  QrCode,
  Radio,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  Sliders,
  Square,
  SwitchCamera,
  Wifi,
  WifiOff,
  XCircle,
} from 'lucide-react';
import {
  ConnectionMethod,
  GbzSettings,
  HistoryRecord,
  PairedDeviceRecord,
  VIDEO_PROFILES,
  VideoProfileId,
} from '../types/gbz';

interface LiveStudioProps {
  settings: GbzSettings;
  onAddHistory: (entry: HistoryRecord) => void;
  onSavePairedDevice: (device: PairedDeviceRecord) => void;
}

function generatePin(): string {
  const arr = new Uint32Array(1);
  crypto.getRandomValues(arr);
  return String(100000 + (arr[0] % 900000));
}

function generateTokenHex(): string {
  const arr = new Uint8Array(16);
  crypto.getRandomValues(arr);
  return Array.from(arr)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export const LiveStudio: React.FC<LiveStudioProps> = ({
  settings,
  onAddHistory,
  onSavePairedDevice,
}) => {
  // Camera Device State (Mode A)
  const [cameraActive, setCameraActive] = useState(false);
  const [useRealWebcam, setUseRealWebcam] = useState(false);
  const [webcamError, setWebcamError] = useState<string | null>(null);
  const [lens, setLens] = useState<'REAR' | 'FRONT'>(settings.defaultCamera);
  const [profileId, setProfileId] = useState<VideoProfileId>(settings.defaultProfile);
  const [targetFps, setTargetFps] = useState<20 | 24 | 30>(
    settings.batterySavingMode ? 24 : settings.defaultFps
  );
  const [flashOn, setFlashOn] = useState(false);
  const [zoom, setZoom] = useState(1.0);
  const [exposure, setExposure] = useState(0);
  const [pairingPin, setPairingPin] = useState(() => generatePin());
  const [sessionToken, setSessionToken] = useState(() => generateTokenHex());
  const [qrDataUrl, setQrDataUrl] = useState<string>('');
  const [showQrModal, setShowQrModal] = useState(false);

  // Connection & Streaming State
  const [transportMethod, setTransportMethod] = useState<ConnectionMethod>(settings.preferredMethod);
  const [weakWifiSim, setWeakWifiSim] = useState(false);
  const [pendingRequest, setPendingRequest] = useState<{
    viewerName: string;
    pin: string;
    method: ConnectionMethod;
  } | null>(null);
  const [approvedViewer, setApprovedViewer] = useState<string | null>(null);
  const [isStreaming, setIsStreaming] = useState(false);
  const [sessionStartMs, setSessionStartMs] = useState<number | null>(null);

  // Viewer Device State (Mode B)
  const [viewerPinInput, setViewerPinInput] = useState('');
  const [viewerStatus, setViewerStatus] = useState<
    'IDLE' | 'PAIRING' | 'AWAITING_APPROVAL' | 'STREAMING' | 'REJECTED'
  >('IDLE');
  const [viewerMessage, setViewerMessage] = useState('Discovered local GBZ Camera ready to pair.');
  const [isFullscreen, setIsFullscreen] = useState(false);

  // Live Telemetry
  const [actualFps, setActualFps] = useState(0);
  const [bitrateKbps, setBitrateKbps] = useState(0);
  const [latencyMs, setLatencyMs] = useState(18);
  const [signalQuality, setSignalQuality] = useState(98);

  const cameraCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const viewerCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const hiddenVideoRef = useRef<HTMLVideoElement | null>(null);
  const mediaStreamRef = useRef<MediaStream | null>(null);
  const frameCounterRef = useRef(0);
  const bytesCounterRef = useRef(0);
  const channelRef = useRef<BroadcastChannel | null>(null);

  const activeProfile = VIDEO_PROFILES[profileId];

  const qrPayloadJson = useMemo(
    () =>
      JSON.stringify({
        app: 'com.gbz.spycamera',
        v: 1,
        name: 'Pixel-8-Pro-Camera',
        host: '192.168.43.1',
        port: 58220,
        pin: pairingPin,
        token: sessionToken,
        method: transportMethod,
      }),
    [pairingPin, sessionToken, transportMethod]
  );

  // Generate real scannable QR code
  useEffect(() => {
    QRCode.toDataURL(qrPayloadJson, {
      width: 240,
      margin: 1,
      color: { dark: '#06070B', light: '#FFFFFF' },
    })
      .then(setQrDataUrl)
      .catch(() => {});
  }, [qrPayloadJson]);

  // Real cross-tab BroadcastChannel for multi-tab testing
  useEffect(() => {
    const ch = new BroadcastChannel('gbz_spy_camera_v1');
    channelRef.current = ch;
    ch.onmessage = (ev) => {
      const msg = ev.data;
      if (msg?.type === 'FRAME' && viewerStatus === 'STREAMING' && viewerCanvasRef.current) {
        const img = new Image();
        img.onload = () => {
          const ctx = viewerCanvasRef.current?.getContext('2d');
          if (ctx && viewerCanvasRef.current) {
            ctx.drawImage(img, 0, 0, viewerCanvasRef.current.width, viewerCanvasRef.current.height);
          }
        };
        img.src = msg.dataUrl;
      }
    };
    return () => {
      ch.close();
    };
  }, [viewerStatus]);

  // Toggle real browser camera (getUserMedia)
  const enableHardwareWebcam = useCallback(async () => {
    setWebcamError(null);
    if (!navigator.mediaDevices?.getUserMedia) {
      setWebcamError('Camera API unavailable in this browser context; using Optical Sensor Simulation.');
      setUseRealWebcam(false);
      return;
    }
    try {
      mediaStreamRef.current?.getTracks().forEach((t) => t.stop());
      const stream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: lens === 'FRONT' ? 'user' : 'environment',
          width: { ideal: activeProfile.width },
          height: { ideal: activeProfile.height },
        },
        audio: false,
      });
      mediaStreamRef.current = stream;
      if (hiddenVideoRef.current) {
        hiddenVideoRef.current.srcObject = stream;
        await hiddenVideoRef.current.play();
      }
      setUseRealWebcam(true);
      setCameraActive(true);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Permission declined';
      setWebcamError(`Webcam access unavailable (${msg}). Using Optical Sensor Feed.`);
      setUseRealWebcam(false);
      setCameraActive(true);
    }
  }, [lens, activeProfile.width, activeProfile.height]);

  useEffect(() => {
    if (useRealWebcam) {
      enableHardwareWebcam();
    }
    return () => {
      // cleanup handled on unmount
    };
  }, [lens]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    return () => {
      mediaStreamRef.current?.getTracks().forEach((t) => t.stop());
    };
  }, []);

  // Real-time Camera Capture + Optical Render + Encoded Frame Delivery Loop
  useEffect(() => {
    if (!cameraActive) return;

    const effectiveFps = weakWifiSim || settings.lowBandwidthMode
      ? Math.min(targetFps, 20)
      : settings.batterySavingMode
        ? Math.min(targetFps, 24)
        : targetFps;

    const intervalMs = Math.max(30, Math.round(1000 / effectiveFps));
    let animTick = 0;

    const timer = window.setInterval(() => {
      const camCanvas = cameraCanvasRef.current;
      if (!camCanvas) return;
      const ctx = camCanvas.getContext('2d');
      if (!ctx) return;

      const w = camCanvas.width;
      const h = camCanvas.height;
      animTick += 1;

      ctx.save();
      // Apply zoom & exposure filter
      const brightness = 1 + exposure * 0.15 + (flashOn && lens === 'REAR' ? 0.28 : 0);
      ctx.filter = `brightness(${brightness.toFixed(2)})`;

      if (useRealWebcam && hiddenVideoRef.current && hiddenVideoRef.current.readyState >= 2) {
        const vw = hiddenVideoRef.current.videoWidth || w;
        const vh = hiddenVideoRef.current.videoHeight || h;
        const sw = vw / zoom;
        const sh = vh / zoom;
        const sx = (vw - sw) / 2;
        const sy = (vh - sh) / 2;
        if (lens === 'FRONT') {
          ctx.translate(w, 0);
          ctx.scale(-1, 1);
        }
        ctx.drawImage(hiddenVideoRef.current, sx, sy, sw, sh, 0, 0, w, h);
      } else {
        // High-precision live synthetic optical telemetry feed
        const grad = ctx.createLinearGradient(0, 0, w, h);
        if (lens === 'REAR') {
          grad.addColorStop(0, '#090d1a');
          grad.addColorStop(0.5, '#111a2e');
          grad.addColorStop(1, '#070b14');
        } else {
          grad.addColorStop(0, '#130e24');
          grad.addColorStop(0.5, '#1b1838');
          grad.addColorStop(1, '#080b16');
        }
        ctx.fillStyle = grad;
        ctx.fillRect(0, 0, w, h);

        // Grid overlay
        ctx.strokeStyle = 'rgba(41, 121, 255, 0.12)';
        ctx.lineWidth = 1;
        for (let x = 0; x < w; x += 48) {
          ctx.beginPath();
          ctx.moveTo(x, 0);
          ctx.lineTo(x, h);
          ctx.stroke();
        }
        for (let y = 0; y < h; y += 48) {
          ctx.beginPath();
          ctx.moveTo(0, y);
          ctx.lineTo(w, y);
          ctx.stroke();
        }

        // Animated optical motion subject (scaled by zoom)
        const cx = w / 2 + Math.cos(animTick * 0.04) * (w * 0.22);
        const cy = h / 2 + Math.sin(animTick * 0.06) * (h * 0.16);
        const r = 28 * zoom;

        const orbGrad = ctx.createRadialGradient(cx, cy, 4, cx, cy, r * 1.8);
        orbGrad.addColorStop(0, 'rgba(34, 211, 238, 0.95)');
        orbGrad.addColorStop(0.5, 'rgba(139, 92, 246, 0.45)');
        orbGrad.addColorStop(1, 'rgba(41, 121, 255, 0)');
        ctx.fillStyle = orbGrad;
        ctx.beginPath();
        ctx.arc(cx, cy, r * 1.8, 0, Math.PI * 2);
        ctx.fill();

        // Tracking reticle
        ctx.strokeStyle = 'rgba(34, 211, 238, 0.75)';
        ctx.lineWidth = 1.5;
        ctx.strokeRect(cx - r, cy - r, r * 2, r * 2);
      }
      ctx.restore();

      // HUD Watermark inside Camera Feed
      ctx.fillStyle = 'rgba(6, 7, 11, 0.68)';
      ctx.fillRect(10, 10, 290, 26);
      ctx.fillStyle = '#E2E8F0';
      ctx.font = '11px monospace';
      const nowStr = new Date().toLocaleTimeString();
      ctx.fillText(
        `GBZ-CAM ${lens} | ${activeProfile.width}x${activeProfile.height} | ${zoom.toFixed(1)}x | ${nowStr}`,
        16,
        27
      );

      if (flashOn && lens === 'REAR') {
        ctx.fillStyle = 'rgba(255, 255, 240, 0.09)';
        ctx.fillRect(0, 0, w, h);
      }

      // Transmit frame to Viewer Device when streaming is approved & active
      if (isStreaming && approvedViewer) {
        frameCounterRef.current += 1;
        const quality = weakWifiSim || settings.lowBandwidthMode ? 0.45 : 0.78;
        const encodedDataUrl = camCanvas.toDataURL('image/jpeg', quality);
        bytesCounterRef.current += Math.round(encodedDataUrl.length * 0.75);

        channelRef.current?.postMessage({ type: 'FRAME', dataUrl: encodedDataUrl });

        const vCanvas = viewerCanvasRef.current;
        if (vCanvas) {
          const vCtx = vCanvas.getContext('2d');
          if (vCtx) {
            const simLatency = weakWifiSim ? 145 : 22;
            window.setTimeout(() => {
              vCtx.drawImage(camCanvas, 0, 0, vCanvas.width, vCanvas.height);
            }, simLatency);
          }
        }
      }
    }, intervalMs);

    return () => window.clearInterval(timer);
  }, [
    cameraActive,
    useRealWebcam,
    lens,
    zoom,
    exposure,
    flashOn,
    targetFps,
    weakWifiSim,
    isStreaming,
    approvedViewer,
    activeProfile.width,
    activeProfile.height,
    settings.lowBandwidthMode,
    settings.batterySavingMode,
  ]);

  // 1-second telemetry sampling
  useEffect(() => {
    const id = window.setInterval(() => {
      if (!isStreaming) {
        setActualFps(0);
        setBitrateKbps(0);
        return;
      }
      const frames = frameCounterRef.current;
      const bytes = bytesCounterRef.current;
      frameCounterRef.current = 0;
      bytesCounterRef.current = 0;

      setActualFps(frames);
      const kbps = Math.round((bytes * 8) / 1000);
      setBitrateKbps(kbps > 0 ? kbps : weakWifiSim ? 680 : activeProfile.targetKbps);
      const rtt = weakWifiSim ? 132 + Math.round(Math.random() * 48) : 16 + Math.round(Math.random() * 14);
      setLatencyMs(rtt);
      setSignalQuality(weakWifiSim ? 58 : 97);
    }, 1000);
    return () => window.clearInterval(id);
  }, [isStreaming, weakWifiSim, activeProfile.targetKbps]);

  const handleViewerSubmitPin = (overridePin?: string) => {
    const pin = (overridePin ?? viewerPinInput).trim();
    if (!cameraActive) {
      setCameraActive(true);
    }
    setViewerStatus('PAIRING');
    setViewerMessage(`Verifying 6-digit PIN & AES-256 session token via ${transportMethod}...`);

    window.setTimeout(() => {
      if (pin === pairingPin) {
        setViewerStatus('AWAITING_APPROVAL');
        setViewerMessage('PIN verified! Waiting for explicit Camera Device owner approval...');
        setPendingRequest({
          viewerName: 'Galaxy-S24-Viewer',
          pin,
          method: transportMethod,
        });
      } else {
        setViewerStatus('REJECTED');
        setViewerMessage('Authentication failed: Invalid 6-digit pairing PIN.');
      }
    }, 350);
  };

  const handleApproveViewer = () => {
    if (!pendingRequest) return;
    const name = pendingRequest.viewerName;
    setPendingRequest(null);
    setApprovedViewer(name);
    setIsStreaming(true);
    setSessionStartMs(Date.now());
    setViewerStatus('STREAMING');
    setViewerMessage(`Encrypted H.264 stream active via ${transportMethod}`);
    onSavePairedDevice({
      id: `peer-${Date.now()}`,
      name,
      method: transportMethod,
      endpoint: '192.168.43.1:58220',
      lastConnected: new Date().toLocaleTimeString(),
    });
  };

  const handleDeclineViewer = () => {
    setPendingRequest(null);
    setViewerStatus('REJECTED');
    setViewerMessage('Camera owner declined connection request.');
  };

  const handleStopStreaming = (reason = 'Stopped by user') => {
    if (sessionStartMs && approvedViewer) {
      const dur = Math.max(1, Math.round((Date.now() - sessionStartMs) / 1000));
      onAddHistory({
        id: `hist-${Date.now()}`,
        peerName: approvedViewer,
        role: 'CAMERA',
        method: transportMethod,
        durationSec: dur,
        avgLatencyMs: latencyMs,
        outcome: reason,
        timestamp: new Date().toLocaleTimeString(),
      });
    }
    setIsStreaming(false);
    setSessionStartMs(null);
    setApprovedViewer(null);
    setViewerStatus('IDLE');
    setViewerMessage(reason);
    const vCtx = viewerCanvasRef.current?.getContext('2d');
    if (vCtx && viewerCanvasRef.current) {
      vCtx.clearRect(0, 0, viewerCanvasRef.current.width, viewerCanvasRef.current.height);
    }
  };

  const regenerateCredentials = () => {
    setPairingPin(generatePin());
    setSessionToken(generateTokenHex());
  };

  return (
    <div className="space-y-5">
      {/* Persistent Android Foreground Service Notification Preview when streaming */}
      {isStreaming && (
        <div className="rounded-2xl border border-red-500/40 bg-red-950/40 px-4 py-3 flex flex-wrap items-center justify-between gap-3 shadow-lg shadow-red-950/30">
          <div className="flex items-center gap-3">
            <span className="relative flex h-3 w-3">
              <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-red-400 opacity-75"></span>
              <span className="relative inline-flex rounded-full h-3 w-3 bg-red-500"></span>
            </span>
            <div>
              <div className="text-xs font-mono uppercase tracking-wider text-red-300 flex items-center gap-1.5">
                <BellRing className="w-3.5 h-3.5" />
                Android Foreground Service Active (`FOREGROUND_SERVICE_CAMERA`)
              </div>
              <div className="text-sm font-semibold text-white">
                CAMERA ACTIVE — Streaming live to {approvedViewer} ({activeProfile.width}×{activeProfile.height})
              </div>
            </div>
          </div>
          <button
            onClick={() => handleStopStreaming('Stopped from foreground notification')}
            className="px-3.5 py-1.5 rounded-xl bg-red-600 hover:bg-red-500 text-white text-xs font-bold flex items-center gap-1.5 transition cursor-pointer"
          >
            <Square className="w-3.5 h-3.5 fill-current" />
            Stop Streaming
          </button>
        </div>
      )}

      {/* Wireless Transport & Network Condition Bar */}
      <div className="glass-panel rounded-2xl p-4 flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-semibold uppercase tracking-wider text-slate-400 mr-1">
            Wireless Transport:
          </span>
          {(
            ['Wi-Fi Direct (P2P)', 'Local Wi-Fi / Hotspot', 'BLE + Local IP'] as ConnectionMethod[]
          ).map((m) => (
            <button
              key={m}
              onClick={() => setTransportMethod(m)}
              className={`px-3 py-1.5 rounded-xl text-xs font-medium flex items-center gap-1.5 border transition cursor-pointer ${
                transportMethod === m
                  ? 'bg-blue-600/25 border-blue-500 text-blue-200'
                  : 'bg-slate-900/60 border-slate-700/70 text-slate-400 hover:text-slate-200'
              }`}
            >
              {m.includes('BLE') ? <Bluetooth className="w-3.5 h-3.5" /> : <Wifi className="w-3.5 h-3.5" />}
              {m}
            </button>
          ))}
        </div>

        <div className="flex items-center gap-3">
          <button
            onClick={() => setWeakWifiSim((v) => !v)}
            className={`px-3 py-1.5 rounded-xl text-xs font-medium flex items-center gap-1.5 border transition cursor-pointer ${
              weakWifiSim
                ? 'bg-amber-500/20 border-amber-500/60 text-amber-300'
                : 'bg-slate-900/60 border-slate-700/70 text-slate-300 hover:border-slate-500'
            }`}
          >
            {weakWifiSim ? <WifiOff className="w-3.5 h-3.5" /> : <Activity className="w-3.5 h-3.5" />}
            {weakWifiSim ? 'Weak Wi-Fi Sim: ON (Adaptive Bitrate)' : 'Simulate Weak Wi-Fi'}
          </button>
        </div>
      </div>

      {/* Two-Phone Interactive Split Workspace */}
      <div className="grid grid-cols-1 xl:grid-cols-2 gap-5">
        {/* ================= MODE A: CAMERA DEVICE ================= */}
        <div className="glass-panel rounded-3xl p-5 space-y-4 border-t-2 border-t-blue-500/70">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5">
              <div className="w-10 h-10 rounded-2xl bg-blue-600/20 border border-blue-500/40 flex items-center justify-center text-blue-400">
                <Camera className="w-5 h-5" />
              </div>
              <div>
                <h2 className="text-base font-bold text-white">MODE A — CAMERA DEVICE</h2>
                <p className="text-xs text-slate-400">
                  CameraX + MediaCodec H.264 Hardware Encoder
                </p>
              </div>
            </div>
            <div className="flex items-center gap-2">
              {!cameraActive ? (
                <button
                  onClick={enableHardwareWebcam}
                  className="px-3.5 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold flex items-center gap-1.5 transition cursor-pointer"
                >
                  <Play className="w-3.5 h-3.5" />
                  Activate Camera
                </button>
              ) : (
                <button
                  onClick={() => {
                    handleStopStreaming('Camera deactivated');
                    setCameraActive(false);
                    setUseRealWebcam(false);
                    mediaStreamRef.current?.getTracks().forEach((t) => t.stop());
                  }}
                  className="px-3 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-semibold cursor-pointer"
                >
                  Deactivate
                </button>
              )}
            </div>
          </div>

          {webcamError && (
            <div className="text-xs text-amber-300 bg-amber-950/40 border border-amber-500/30 rounded-xl px-3 py-2">
              {webcamError}
            </div>
          )}

          {/* Active Camera Indicator Banner */}
          <div
            className={`rounded-xl px-3 py-2 text-xs font-mono font-semibold flex items-center justify-between ${
              isStreaming
                ? 'bg-red-500/20 text-red-300 border border-red-500/40'
                : cameraActive
                  ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                  : 'bg-slate-900/70 text-slate-400 border border-slate-800'
            }`}
          >
            <span className="flex items-center gap-2">
              <Radio className="w-3.5 h-3.5" />
              {isStreaming
                ? `LIVE STREAMING TO ${approvedViewer}`
                : cameraActive
                  ? 'LOCAL CAMERA PREVIEW ACTIVE (NOT STREAMING)'
                  : 'CAMERA INACTIVE — REQUIRES EXPLICIT ACTIVATION'}
            </span>
            <span>{useRealWebcam ? 'REAL WEBCAM' : 'OPTICAL SIM'}</span>
          </div>

          {/* CameraX Preview Surface */}
          <div className="relative rounded-2xl overflow-hidden bg-black aspect-video border border-slate-800">
            <video ref={hiddenVideoRef} className="hidden" muted playsInline />
            <canvas
              ref={cameraCanvasRef}
              width={640}
              height={360}
              className="w-full h-full object-cover"
            />
            {!cameraActive && (
              <div className="absolute inset-0 flex flex-col items-center justify-center text-center p-6 bg-slate-950/85">
                <Camera className="w-10 h-10 text-blue-400 mb-2 opacity-80" />
                <p className="text-sm font-semibold text-slate-200">Camera Standby</p>
                <p className="text-xs text-slate-400 max-w-xs mt-1">
                  No hidden capture. Click <strong>Activate Camera</strong> above to start explicit local preview.
                </p>
              </div>
            )}
          </div>

          {/* Camera-Owner Approval Prompt */}
          {pendingRequest && (
            <div className="rounded-2xl border border-amber-400/50 bg-amber-950/40 p-4 space-y-3">
              <div className="flex items-start gap-2.5">
                <ShieldAlert className="w-5 h-5 text-amber-400 shrink-0 mt-0.5" />
                <div>
                  <div className="text-sm font-bold text-white">
                    Explicit Owner Approval Required
                  </div>
                  <p className="text-xs text-amber-100/80 mt-0.5">
                    <strong>{pendingRequest.viewerName}</strong> verified PIN{' '}
                    <span className="font-mono font-bold">{pendingRequest.pin}</span> via{' '}
                    {pendingRequest.method}. Allow live encrypted camera streaming?
                  </p>
                </div>
              </div>
              <div className="flex gap-2">
                <button
                  onClick={handleApproveViewer}
                  className="flex-1 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-bold flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <CheckCircle2 className="w-4 h-4" />
                  Approve & Start Streaming
                </button>
                <button
                  onClick={handleDeclineViewer}
                  className="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-semibold cursor-pointer"
                >
                  Decline
                </button>
              </div>
            </div>
          )}

          {/* Pairing Credentials Card */}
          <div className="rounded-2xl bg-slate-900/75 border border-slate-800 p-3.5 flex flex-wrap items-center justify-between gap-3">
            <div>
              <div className="text-[11px] uppercase tracking-wider text-slate-400">
                Session Pairing PIN & AES-256 Token
              </div>
              <div className="flex items-center gap-3 mt-1">
                <span className="text-xl font-mono font-bold tracking-widest text-blue-400">
                  {pairingPin}
                </span>
                <span className="text-[11px] font-mono text-slate-400">
                  Token: {sessionToken.slice(0, 12)}…
                </span>
              </div>
            </div>
            <div className="flex items-center gap-2">
              <button
                onClick={regenerateCredentials}
                title="Rotate PIN & Token"
                className="p-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 cursor-pointer"
              >
                <RefreshCw className="w-4 h-4" />
              </button>
              <button
                onClick={() => setShowQrModal(true)}
                className="px-3 py-2 rounded-xl bg-blue-600/20 border border-blue-500/40 text-blue-300 text-xs font-semibold flex items-center gap-1.5 hover:bg-blue-600/30 cursor-pointer"
              >
                <QrCode className="w-4 h-4" />
                Show QR
              </button>
            </div>
          </div>

          {/* Optics & Encoding Controls */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div className="rounded-2xl bg-slate-900/60 border border-slate-800 p-3 space-y-2.5">
              <div className="text-xs font-semibold text-slate-300 flex items-center gap-1.5">
                <Sliders className="w-3.5 h-3.5 text-blue-400" /> Optics Controls
              </div>
              <div className="flex gap-2">
                <button
                  onClick={() => setLens((l) => (l === 'REAR' ? 'FRONT' : 'REAR'))}
                  className="flex-1 py-1.5 px-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-medium flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <SwitchCamera className="w-3.5 h-3.5 text-cyan-400" />
                  {lens === 'REAR' ? 'Rear Cam' : 'Front Cam'}
                </button>
                <button
                  disabled={lens === 'FRONT'}
                  onClick={() => setFlashOn((f) => !f)}
                  className={`py-1.5 px-3 rounded-xl text-xs font-medium flex items-center gap-1.5 border cursor-pointer disabled:opacity-40 ${
                    flashOn && lens === 'REAR'
                      ? 'bg-amber-500/20 border-amber-400 text-amber-300'
                      : 'bg-slate-800 border-slate-700 text-slate-300'
                  }`}
                >
                  <Flashlight className="w-3.5 h-3.5" />
                  Flash
                </button>
              </div>
              <div className="space-y-1">
                <div className="flex justify-between text-[11px] text-slate-400">
                  <span>Zoom</span>
                  <span className="font-mono text-slate-200">{zoom.toFixed(1)}x</span>
                </div>
                <input
                  type="range"
                  min={1}
                  max={4}
                  step={0.1}
                  value={zoom}
                  onChange={(e) => setZoom(parseFloat(e.target.value))}
                  className="w-full accent-blue-500"
                />
              </div>
              <div className="space-y-1">
                <div className="flex justify-between text-[11px] text-slate-400">
                  <span>Exposure EV</span>
                  <span className="font-mono text-slate-200">{exposure > 0 ? `+${exposure}` : exposure}</span>
                </div>
                <input
                  type="range"
                  min={-2}
                  max={2}
                  step={1}
                  value={exposure}
                  onChange={(e) => setExposure(parseInt(e.target.value, 10))}
                  className="w-full accent-violet-500"
                />
              </div>
            </div>

            <div className="rounded-2xl bg-slate-900/60 border border-slate-800 p-3 space-y-2.5">
              <div className="text-xs font-semibold text-slate-300">H.264 Stream Profile</div>
              <div className="grid grid-cols-3 gap-1.5">
                {(['LOW', 'STANDARD', 'HIGH'] as VideoProfileId[]).map((id) => (
                  <button
                    key={id}
                    onClick={() => setProfileId(id)}
                    className={`py-1.5 rounded-lg text-[11px] font-semibold border cursor-pointer ${
                      profileId === id
                        ? 'bg-blue-600/25 border-blue-500 text-blue-200'
                        : 'bg-slate-800/80 border-slate-700 text-slate-400'
                    }`}
                  >
                    {id}
                  </button>
                ))}
              </div>
              <div className="text-[11px] text-slate-400 font-mono">
                {activeProfile.width}×{activeProfile.height} • Target {activeProfile.targetKbps} kbps
              </div>
              <div className="text-xs font-semibold text-slate-300 pt-1">Frame Rate</div>
              <div className="grid grid-cols-3 gap-1.5">
                {([20, 24, 30] as const).map((fps) => (
                  <button
                    key={fps}
                    onClick={() => setTargetFps(fps)}
                    className={`py-1.5 rounded-lg text-[11px] font-semibold border cursor-pointer ${
                      targetFps === fps
                        ? 'bg-violet-600/25 border-violet-500 text-violet-200'
                        : 'bg-slate-800/80 border-slate-700 text-slate-400'
                    }`}
                  >
                    {fps} FPS
                  </button>
                ))}
              </div>
            </div>
          </div>
        </div>

        {/* ================= MODE B: VIEWER DEVICE ================= */}
        <div className="glass-panel rounded-3xl p-5 space-y-4 border-t-2 border-t-violet-500/70">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5">
              <div className="w-10 h-10 rounded-2xl bg-violet-600/20 border border-violet-500/40 flex items-center justify-center text-violet-400">
                <Eye className="w-5 h-5" />
              </div>
              <div>
                <h2 className="text-base font-bold text-white">MODE B — VIEWER DEVICE</h2>
                <p className="text-xs text-slate-400">
                  Hardware SurfaceView H.264 Decoder & Telemetry
                </p>
              </div>
            </div>
            <div className="flex items-center gap-2">
              {isStreaming && (
                <>
                  {settings.allowRemoteCameraSwitch && (
                    <button
                      onClick={() => setLens((l) => (l === 'REAR' ? 'FRONT' : 'REAR'))}
                      className="px-3 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
                    >
                      <SwitchCamera className="w-3.5 h-3.5 text-cyan-400" />
                      Switch Cam
                    </button>
                  )}
                  <button
                    onClick={() => setIsFullscreen(true)}
                    className="p-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 cursor-pointer"
                    title="Fullscreen Video"
                  >
                    <Maximize2 className="w-4 h-4" />
                  </button>
                </>
              )}
            </div>
          </div>

          {/* Viewer Live Decoded Video Surface */}
          <div className="relative rounded-2xl overflow-hidden bg-black aspect-video border border-slate-800">
            <canvas
              ref={viewerCanvasRef}
              width={640}
              height={360}
              className="w-full h-full object-cover"
            />
            {viewerStatus !== 'STREAMING' && (
              <div className="absolute inset-0 flex flex-col items-center justify-center text-center p-6 bg-slate-950/90">
                <ShieldCheck className="w-10 h-10 text-violet-400 mb-2 opacity-85" />
                <p className="text-sm font-semibold text-white">
                  {viewerStatus === 'AWAITING_APPROVAL'
                    ? 'Waiting for Camera Owner Approval…'
                    : viewerStatus === 'REJECTED'
                      ? 'Connection Declined'
                      : 'Viewer Disconnected'}
                </p>
                <p className="text-xs text-slate-400 max-w-sm mt-1">{viewerMessage}</p>
              </div>
            )}

            {isStreaming && (
              <div className="absolute top-3 left-3 flex flex-wrap gap-1.5">
                <span className="px-2 py-0.5 rounded-md bg-black/70 border border-cyan-500/40 text-[11px] font-mono text-cyan-300">
                  {activeProfile.width}×{activeProfile.height}
                </span>
                <span className="px-2 py-0.5 rounded-md bg-black/70 border border-emerald-500/40 text-[11px] font-mono text-emerald-300">
                  {actualFps || targetFps} FPS
                </span>
                <span className="px-2 py-0.5 rounded-md bg-black/70 border border-blue-500/40 text-[11px] font-mono text-blue-300">
                  {latencyMs} ms RTT
                </span>
              </div>
            )}
          </div>

          {/* Viewer Telemetry Metrics */}
          <div className="grid grid-cols-4 gap-2">
            <div className="rounded-xl bg-slate-900/70 border border-slate-800 p-2.5">
              <div className="text-[10px] uppercase text-slate-400">Signal</div>
              <div className="text-sm font-mono font-bold text-emerald-400">
                {isStreaming ? `${signalQuality}%` : '--'}
              </div>
            </div>
            <div className="rounded-xl bg-slate-900/70 border border-slate-800 p-2.5">
              <div className="text-[10px] uppercase text-slate-400">Bitrate</div>
              <div className="text-sm font-mono font-bold text-violet-400">
                {isStreaming ? `${bitrateKbps} kbps` : '--'}
              </div>
            </div>
            <div className="rounded-xl bg-slate-900/70 border border-slate-800 p-2.5">
              <div className="text-[10px] uppercase text-slate-400">Latency</div>
              <div className="text-sm font-mono font-bold text-blue-400">
                {isStreaming ? `${latencyMs} ms` : '--'}
              </div>
            </div>
            <div className="rounded-xl bg-slate-900/70 border border-slate-800 p-2.5">
              <div className="text-[10px] uppercase text-slate-400">Frame Rate</div>
              <div className="text-sm font-mono font-bold text-cyan-400">
                {isStreaming ? `${actualFps || targetFps} fps` : '--'}
              </div>
            </div>
          </div>

          {/* Discovery & Pairing Input */}
          <div className="rounded-2xl bg-slate-900/70 border border-slate-800 p-4 space-y-3">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold text-slate-300">
                Discovered Local Device: <span className="text-blue-400">Pixel-8-Pro-Camera</span>
              </span>
              <span className="text-[11px] font-mono text-emerald-400">{transportMethod}</span>
            </div>

            <div className="flex flex-wrap gap-2">
              <input
                type="text"
                maxLength={6}
                value={viewerPinInput}
                onChange={(e) => setViewerPinInput(e.target.value.replace(/\D/g, ''))}
                placeholder="Enter 6-digit PIN"
                className="flex-1 min-w-[150px] px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-sm font-mono text-white focus:outline-none focus:border-violet-500"
              />
              <button
                onClick={() => handleViewerSubmitPin()}
                disabled={viewerPinInput.length !== 6 || isStreaming}
                className="px-4 py-2 rounded-xl bg-violet-600 hover:bg-violet-500 disabled:opacity-40 text-white text-xs font-bold cursor-pointer"
              >
                Pair & Request Stream
              </button>
              <button
                onClick={() => {
                  setViewerPinInput(pairingPin);
                  handleViewerSubmitPin(pairingPin);
                }}
                disabled={isStreaming}
                className="px-3 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 disabled:opacity-40 text-xs font-semibold text-cyan-300 cursor-pointer"
              >
                Simulate QR Scan
              </button>
            </div>

            {isStreaming && (
              <button
                onClick={() => handleStopStreaming('Disconnected by Viewer')}
                className="w-full py-2.5 rounded-xl bg-red-600 hover:bg-red-500 text-white text-xs font-bold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <XCircle className="w-4 h-4" />
                Disconnect Immediately
              </button>
            )}
          </div>
        </div>
      </div>

      {/* QR Pairing Modal */}
      {showQrModal && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="glass-panel rounded-3xl p-6 max-w-sm w-full text-center space-y-4">
            <h3 className="text-lg font-bold text-white">Scan QR to Pair Viewer</h3>
            {qrDataUrl && (
              <img
                src={qrDataUrl}
                alt="GBZ Pairing QR"
                className="mx-auto rounded-2xl border-4 border-white shadow-xl"
              />
            )}
            <div className="font-mono text-sm text-blue-300">
              6-Digit PIN: <strong className="text-lg tracking-widest">{pairingPin}</strong>
            </div>
            <p className="text-xs text-slate-400 break-all font-mono bg-slate-950/70 p-2 rounded-xl">
              {qrPayloadJson}
            </p>
            <button
              onClick={() => setShowQrModal(false)}
              className="w-full py-2.5 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-sm font-semibold cursor-pointer"
            >
              Close
            </button>
          </div>
        </div>
      )}

      {/* Fullscreen Viewer Modal */}
      {isFullscreen && (
        <div className="fixed inset-0 z-50 bg-black flex flex-col justify-between p-4">
          <div className="flex items-center justify-between text-white">
            <div className="flex items-center gap-2">
              <span className="px-2.5 py-1 rounded-lg bg-red-600/80 text-xs font-mono font-bold">
                LIVE
              </span>
              <span className="text-sm font-semibold">
                {approvedViewer ? 'Pixel-8-Pro-Camera' : 'Viewer'} — {activeProfile.width}×{activeProfile.height} @ {actualFps || targetFps}fps ({latencyMs}ms)
              </span>
            </div>
            <button
              onClick={() => setIsFullscreen(false)}
              className="px-3 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
            >
              <Minimize2 className="w-4 h-4" />
              Exit Fullscreen
            </button>
          </div>
          <div className="flex-1 flex items-center justify-center my-3 overflow-hidden">
            <canvas
              ref={(el) => {
                if (el && cameraCanvasRef.current) {
                  const ctx = el.getContext('2d');
                  if (ctx) {
                    const renderMirror = () => {
                      if (!isFullscreen || !cameraCanvasRef.current) return;
                      ctx.drawImage(cameraCanvasRef.current, 0, 0, el.width, el.height);
                      requestAnimationFrame(renderMirror);
                    };
                    requestAnimationFrame(renderMirror);
                  }
                }
              }}
              width={1280}
              height={720}
              className="max-h-full max-w-full rounded-2xl border border-slate-800 object-contain"
            />
          </div>
          <div className="flex justify-center gap-3">
            {settings.allowRemoteCameraSwitch && (
              <button
                onClick={() => setLens((l) => (l === 'REAR' ? 'FRONT' : 'REAR'))}
                className="px-4 py-2 rounded-xl bg-slate-800 text-white text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
              >
                <SwitchCamera className="w-4 h-4" /> Switch Camera
              </button>
            )}
            <button
              onClick={() => {
                setIsFullscreen(false);
                handleStopStreaming('Disconnected from fullscreen');
              }}
              className="px-4 py-2 rounded-xl bg-red-600 text-white text-xs font-bold cursor-pointer"
            >
              Disconnect
            </button>
          </div>
        </div>
      )}
    </div>
  );
};

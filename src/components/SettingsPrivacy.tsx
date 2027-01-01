import React from 'react';
import {
  BatteryCharging,
  CheckCircle2,
  Cpu,
  History,
  Lock,
  Moon,
  ShieldCheck,
  Sun,
  Trash2,
  UserCheck,
} from 'lucide-react';
import {
  ConnectionMethod,
  GbzSettings,
  HistoryRecord,
  PairedDeviceRecord,
  VIDEO_PROFILES,
  VideoProfileId,
} from '../types/gbz';

interface SettingsPrivacyProps {
  settings: GbzSettings;
  onUpdateSettings: (patch: Partial<GbzSettings>) => void;
  pairedDevices: PairedDeviceRecord[];
  onRemovePairedDevice: (id: string) => void;
  history: HistoryRecord[];
  onClearHistory: () => void;
}

export const SettingsPrivacy: React.FC<SettingsPrivacyProps> = ({
  settings,
  onUpdateSettings,
  pairedDevices,
  onRemovePairedDevice,
  history,
  onClearHistory,
}) => {
  const hasWebRtc = typeof RTCPeerConnection !== 'undefined';
  const hasMediaDevices = typeof navigator !== 'undefined' && !!navigator.mediaDevices?.getUserMedia;

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
      {/* Left Column: Preferences */}
      <div className="lg:col-span-7 space-y-5">
        <div className="glass-panel rounded-3xl p-5 space-y-4">
          <h2 className="text-base font-bold text-white">Application Settings (DataStore Mirror)</h2>

          <div className="space-y-2">
            <label className="text-xs font-semibold text-slate-300">Default Camera Lens</label>
            <div className="grid grid-cols-2 gap-2">
              {(['REAR', 'FRONT'] as const).map((cam) => (
                <button
                  key={cam}
                  onClick={() => onUpdateSettings({ defaultCamera: cam })}
                  className={`py-2 rounded-xl text-xs font-semibold border cursor-pointer ${
                    settings.defaultCamera === cam
                      ? 'bg-blue-600/25 border-blue-500 text-blue-200'
                      : 'bg-slate-900/70 border-slate-800 text-slate-400'
                  }`}
                >
                  {cam === 'REAR' ? 'Rear Camera' : 'Front Camera'}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <label className="text-xs font-semibold text-slate-300">Default Video Quality</label>
            <div className="grid grid-cols-3 gap-2">
              {(['LOW', 'STANDARD', 'HIGH'] as VideoProfileId[]).map((p) => (
                <button
                  key={p}
                  onClick={() => onUpdateSettings({ defaultProfile: p })}
                  className={`py-2 px-2 rounded-xl text-xs font-semibold border cursor-pointer ${
                    settings.defaultProfile === p
                      ? 'bg-blue-600/25 border-blue-500 text-blue-200'
                      : 'bg-slate-900/70 border-slate-800 text-slate-400'
                  }`}
                >
                  {VIDEO_PROFILES[p].label}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <label className="text-xs font-semibold text-slate-300">Default Target FPS</label>
            <div className="grid grid-cols-3 gap-2">
              {([20, 24, 30] as const).map((fps) => (
                <button
                  key={fps}
                  onClick={() => onUpdateSettings({ defaultFps: fps })}
                  className={`py-2 rounded-xl text-xs font-semibold border cursor-pointer ${
                    settings.defaultFps === fps
                      ? 'bg-violet-600/25 border-violet-500 text-violet-200'
                      : 'bg-slate-900/70 border-slate-800 text-slate-400'
                  }`}
                >
                  {fps} FPS
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <label className="text-xs font-semibold text-slate-300">Preferred Connection Method</label>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
              {(
                ['Wi-Fi Direct (P2P)', 'Local Wi-Fi / Hotspot', 'BLE + Local IP'] as ConnectionMethod[]
              ).map((m) => (
                <button
                  key={m}
                  onClick={() => onUpdateSettings({ preferredMethod: m })}
                  className={`py-2 px-2 rounded-xl text-xs font-semibold border cursor-pointer ${
                    settings.preferredMethod === m
                      ? 'bg-cyan-600/20 border-cyan-500 text-cyan-200'
                      : 'bg-slate-900/70 border-slate-800 text-slate-400'
                  }`}
                >
                  {m}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-2 pt-2 border-t border-slate-800">
            {[
              {
                key: 'autoReconnect',
                label: 'Automatic Reconnection (Saved Approved Peers)',
                val: settings.autoReconnect,
              },
              {
                key: 'batterySavingMode',
                label: 'Battery-Saving Mode (Caps FPS & Thermal Load)',
                val: settings.batterySavingMode,
              },
              {
                key: 'lowBandwidthMode',
                label: 'Low-Bandwidth Adaptive Mode',
                val: settings.lowBandwidthMode,
              },
              {
                key: 'allowRemoteCameraSwitch',
                label: 'Permit Viewer to Request Camera Switch',
                val: settings.allowRemoteCameraSwitch,
              },
              {
                key: 'soundAndVibration',
                label: 'Sound & Vibration Feedback',
                val: settings.soundAndVibration,
              },
            ].map((item) => (
              <label
                key={item.key}
                className="flex items-center justify-between py-2 px-3 rounded-xl bg-slate-900/60 border border-slate-800/80 cursor-pointer"
              >
                <span className="text-xs font-medium text-slate-200">{item.label}</span>
                <input
                  type="checkbox"
                  checked={item.val}
                  onChange={(e) => onUpdateSettings({ [item.key]: e.target.checked })}
                  className="w-4 h-4 accent-blue-500"
                />
              </label>
            ))}
          </div>

          <div className="flex items-center justify-between pt-2">
            <span className="text-xs font-semibold text-slate-300">Interface Theme</span>
            <button
              onClick={() =>
                onUpdateSettings({ theme: settings.theme === 'dark' ? 'light' : 'dark' })
              }
              className="px-3.5 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-white flex items-center gap-2 cursor-pointer"
            >
              {settings.theme === 'dark' ? (
                <>
                  <Moon className="w-3.5 h-3.5 text-violet-400" /> Futuristic Dark
                </>
              ) : (
                <>
                  <Sun className="w-3.5 h-3.5 text-amber-400" /> Clean Light
                </>
              )}
            </button>
          </div>
        </div>

        {/* Paired Devices & Connection History */}
        <div className="glass-panel rounded-3xl p-5 space-y-4">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-white flex items-center gap-2">
              <History className="w-4 h-4 text-blue-400" />
              Paired Devices ({pairedDevices.length}) & History ({history.length})
            </h3>
            <button
              onClick={onClearHistory}
              className="px-3 py-1.5 rounded-xl bg-red-600/20 border border-red-500/40 text-red-300 text-xs font-semibold flex items-center gap-1.5 cursor-pointer"
            >
              <Trash2 className="w-3.5 h-3.5" />
              Clear History
            </button>
          </div>

          {pairedDevices.length > 0 && (
            <div className="space-y-1.5">
              {pairedDevices.map((d) => (
                <div
                  key={d.id}
                  className="flex items-center justify-between rounded-xl bg-slate-900/70 border border-slate-800 px-3 py-2 text-xs"
                >
                  <div>
                    <div className="font-semibold text-slate-200">{d.name}</div>
                    <div className="text-slate-400">
                      {d.method} • {d.endpoint}
                    </div>
                  </div>
                  <button
                    onClick={() => onRemovePairedDevice(d.id)}
                    className="text-red-400 hover:text-red-300 cursor-pointer"
                  >
                    Forget
                  </button>
                </div>
              ))}
            </div>
          )}

          {history.length === 0 ? (
            <p className="text-xs text-slate-400">
              No completed streaming sessions recorded locally yet. Start a stream in Live Two-Phone Studio to log history.
            </p>
          ) : (
            <div className="space-y-1.5">
              {history.map((h) => (
                <div
                  key={h.id}
                  className="rounded-xl bg-slate-900/70 border border-slate-800 px-3 py-2 text-xs flex justify-between"
                >
                  <span className="text-slate-200 font-medium">
                    {h.peerName} ({h.role}) — {h.durationSec}s • {h.avgLatencyMs}ms
                  </span>
                  <span className="text-slate-400">{h.outcome}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Right Column: Privacy, Compatibility & Developer Credit */}
      <div className="lg:col-span-5 space-y-5">
        <div className="glass-panel rounded-3xl p-5 space-y-3 border-t-2 border-t-emerald-500/70">
          <h3 className="text-base font-bold text-white flex items-center gap-2">
            <ShieldCheck className="w-5 h-5 text-emerald-400" />
            Security & Privacy Commitments
          </h3>
          <ul className="space-y-2.5 text-xs text-slate-300">
            <li className="flex items-start gap-2">
              <Lock className="w-4 h-4 text-blue-400 shrink-0 mt-0.5" />
              <span>
                <strong>AES-256-GCM + HMAC-SHA256:</strong> Every frame and command is authenticated and encrypted locally using ephemeral 6-digit PIN + 256-bit session keys.
              </span>
            </li>
            <li className="flex items-start gap-2">
              <UserCheck className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
              <span>
                <strong>Explicit Owner Approval:</strong> Zero automatic camera activation, zero hidden surveillance, and zero permission bypasses.
              </span>
            </li>
            <li className="flex items-start gap-2">
              <BatteryCharging className="w-4 h-4 text-violet-400 shrink-0 mt-0.5" />
              <span>
                <strong>100% Free & Local Only:</strong> No Firebase, no Supabase, no cloud relay, and no subscription fees.
              </span>
            </li>
          </ul>
        </div>

        <div className="glass-panel rounded-3xl p-5 space-y-2.5">
          <h3 className="text-sm font-bold text-white flex items-center gap-2">
            <Cpu className="w-4 h-4 text-cyan-400" />
            Browser & Runtime Capability Check
          </h3>
          <div className="text-xs space-y-1.5 text-slate-300">
            <div className="flex justify-between">
              <span>MediaDevices Camera API:</span>
              <span className="font-mono text-emerald-400">{hasMediaDevices ? 'Supported' : 'Unavailable'}</span>
            </div>
            <div className="flex justify-between">
              <span>WebRTC / Local Channel:</span>
              <span className="font-mono text-emerald-400">{hasWebRtc ? 'Supported' : 'Fallback'}</span>
            </div>
            <div className="flex justify-between">
              <span>Android Target SDK:</span>
              <span className="font-mono text-blue-300">API 35 (Min API 26)</span>
            </div>
          </div>
        </div>

        <div className="glass-panel rounded-3xl p-5 space-y-2 border border-blue-500/30 bg-gradient-to-br from-blue-950/35 to-violet-950/30">
          <div className="text-xs uppercase tracking-wider text-blue-300 font-semibold">
            About Developer & Creator
          </div>
          <div className="text-lg font-bold text-white">Ghassan Bin Zia</div>
          <p className="text-xs text-slate-300 leading-relaxed">
            Creator & Lead Developer of <strong>GBZ Spy Camera — Ultimate Edition</strong> (`com.gbz.spycamera`). Engineered for reliable local wireless remote camera monitoring with transparent privacy safeguards.
          </p>
          <div className="pt-1 flex items-center gap-2 text-xs text-emerald-300 font-medium">
            <CheckCircle2 className="w-4 h-4" />
            Developed by Ghassan Bin Zia
          </div>
        </div>
      </div>
    </div>
  );
};

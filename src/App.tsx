import { useEffect, useState } from 'react';
import {
  Camera,
  CheckCircle2,
  Code2,
  Download,
  GitBranch,
  Settings,
  ShieldCheck,
} from 'lucide-react';
import { LiveStudio } from './components/LiveStudio';
import { AndroidExplorer } from './components/AndroidExplorer';
import { BuildGuide } from './components/BuildGuide';
import { SettingsPrivacy } from './components/SettingsPrivacy';
import { ANDROID_PROJECT_FILES } from './data/androidProjectBundle';
import { GbzSettings, HistoryRecord, PairedDeviceRecord } from './types/gbz';
import { downloadAndroidProjectZip } from './utils/zipDownload';

type TabId = 'studio' | 'explorer' | 'build' | 'settings';

const DEFAULT_SETTINGS: GbzSettings = {
  defaultCamera: 'REAR',
  defaultProfile: 'STANDARD',
  defaultFps: 30,
  preferredMethod: 'Wi-Fi Direct (P2P)',
  autoReconnect: true,
  batterySavingMode: false,
  lowBandwidthMode: false,
  soundAndVibration: true,
  theme: 'dark',
  allowRemoteCameraSwitch: true,
};

const STORAGE_KEYS = {
  SETTINGS: 'gbz_spy_cam_settings_v1',
  PAIRED: 'gbz_spy_cam_paired_v1',
  HISTORY: 'gbz_spy_cam_history_v1',
};

export function App() {
  const [activeTab, setActiveTab] = useState<TabId>('studio');
  const [zipToast, setZipToast] = useState<string | null>(null);
  const [downloading, setDownloading] = useState(false);

  const [settings, setSettings] = useState<GbzSettings>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.SETTINGS);
      return raw ? { ...DEFAULT_SETTINGS, ...JSON.parse(raw) } : DEFAULT_SETTINGS;
    } catch {
      return DEFAULT_SETTINGS;
    }
  });

  const [pairedDevices, setPairedDevices] = useState<PairedDeviceRecord[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.PAIRED);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  });

  const [history, setHistory] = useState<HistoryRecord[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.HISTORY);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  });

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.SETTINGS, JSON.stringify(settings));
  }, [settings]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.PAIRED, JSON.stringify(pairedDevices));
  }, [pairedDevices]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.HISTORY, JSON.stringify(history));
  }, [history]);

  const handleDownloadZip = async () => {
    setDownloading(true);
    try {
      const res = await downloadAndroidProjectZip();
      setZipToast(
        `Downloaded GBZ-Spy-Camera-Android.zip (${res.fileCount} files, ${res.sizeKb} KB)`
      );
      setTimeout(() => setZipToast(null), 5000);
    } finally {
      setDownloading(false);
    }
  };

  const handleUpdateSettings = (patch: Partial<GbzSettings>) => {
    setSettings((prev) => ({ ...prev, ...patch }));
  };

  const handleSavePairedDevice = (device: PairedDeviceRecord) => {
    setPairedDevices((prev) => [
      device,
      ...prev.filter((d) => d.name !== device.name).slice(0, 9),
    ]);
  };

  const handleAddHistory = (entry: HistoryRecord) => {
    setHistory((prev) => [entry, ...prev].slice(0, 25));
  };

  const isLight = settings.theme === 'light';

  return (
    <div
      className={`min-h-screen transition-colors ${
        isLight
          ? 'light-mode bg-slate-100 text-slate-900'
          : 'bg-[#06070B] text-slate-100'
      }`}
    >
      {/* Subtle Ambient Futuristic Glow */}
      {!isLight && (
        <div className="pointer-events-none fixed inset-0 overflow-hidden">
          <div className="absolute -top-40 -left-40 w-96 h-96 rounded-full bg-blue-600/12 blur-3xl" />
          <div className="absolute top-1/3 -right-40 w-96 h-96 rounded-full bg-violet-600/12 blur-3xl" />
        </div>
      )}

      <div className="relative max-w-7xl mx-auto px-4 sm:px-6 py-5 space-y-5">
        {/* Top Header */}
        <header className="glass-panel rounded-3xl px-5 py-4 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3.5">
            {/* Custom GBZ Spy Camera SVG Logo */}
            <svg width="46" height="46" viewBox="0 0 108 108" className="shrink-0">
              <defs>
                <linearGradient id="gbzRing" x1="0%" y1="0%" x2="100%" y2="100%">
                  <stop offset="0%" stopColor="#2979FF" />
                  <stop offset="100%" stopColor="#8B5CF6" />
                </linearGradient>
              </defs>
              <circle cx="54" cy="54" r="50" fill="#10131E" stroke="url(#gbzRing)" strokeWidth="5" />
              <circle cx="54" cy="54" r="32" fill="#171C2B" stroke="#8B5CF6" strokeWidth="2.5" />
              <circle cx="54" cy="54" r="18" fill="#2979FF" />
              <circle cx="60" cy="48" r="5" fill="#E0F2FE" />
            </svg>
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <h1 className="text-lg sm:text-xl font-extrabold tracking-tight">
                  GBZ Spy Camera
                </h1>
                <span className="px-2 py-0.5 rounded-full bg-blue-600/20 border border-blue-500/40 text-[10px] font-mono font-bold text-blue-400">
                  ULTIMATE EDITION
                </span>
              </div>
              <p className="text-xs text-slate-400">
                Android Package: <span className="font-mono text-cyan-400">com.gbz.spycamera</span> • Developed by{' '}
                <strong className={isLight ? 'text-slate-900' : 'text-white'}>Ghassan Bin Zia</strong>
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <span className="px-3 py-1.5 rounded-xl bg-emerald-500/15 border border-emerald-500/30 text-emerald-400 text-xs font-medium flex items-center gap-1.5">
              <ShieldCheck className="w-3.5 h-3.5" />
              100% Free • Local Only
            </span>
            <button
              onClick={handleDownloadZip}
              disabled={downloading}
              className="px-4 py-2 rounded-xl bg-gradient-to-r from-blue-600 to-violet-600 hover:opacity-95 text-white text-xs font-bold flex items-center gap-2 shadow-lg shadow-blue-900/30 cursor-pointer"
            >
              <Download className="w-4 h-4" />
              {downloading
                ? 'Packaging ZIP…'
                : `Download Android Project (.zip • ${ANDROID_PROJECT_FILES.length} files)`}
            </button>
          </div>
        </header>

        {zipToast && (
          <div className="rounded-2xl bg-emerald-950/60 border border-emerald-500/40 px-4 py-3 text-xs text-emerald-200 flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0" />
            {zipToast}
          </div>
        )}

        {/* Primary Tab Bar */}
        <nav className="flex flex-wrap gap-2">
          {[
            { id: 'studio' as const, label: 'Live Two-Phone Studio', icon: Camera },
            {
              id: 'explorer' as const,
              label: `Android Source Explorer (${ANDROID_PROJECT_FILES.length})`,
              icon: Code2,
            },
            { id: 'build' as const, label: 'GitHub Actions APK Build', icon: GitBranch },
            { id: 'settings' as const, label: 'Settings & Privacy', icon: Settings },
          ].map((tab) => {
            const Icon = tab.icon;
            const active = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                onClick={() => setActiveTab(tab.id)}
                className={`px-4 py-2.5 rounded-2xl text-xs font-semibold flex items-center gap-2 border transition cursor-pointer ${
                  active
                    ? 'bg-blue-600 text-white border-blue-500 shadow-md shadow-blue-900/30'
                    : isLight
                      ? 'bg-white border-slate-200 text-slate-700 hover:bg-slate-50'
                      : 'bg-slate-900/70 border-slate-800 text-slate-300 hover:border-slate-600'
                }`}
              >
                <Icon className="w-4 h-4" />
                {tab.label}
              </button>
            );
          })}
        </nav>

        {/* Active View */}
        <main>
          {activeTab === 'studio' && (
            <LiveStudio
              settings={settings}
              onAddHistory={handleAddHistory}
              onSavePairedDevice={handleSavePairedDevice}
            />
          )}
          {activeTab === 'explorer' && <AndroidExplorer />}
          {activeTab === 'build' && <BuildGuide onDownloadZip={handleDownloadZip} />}
          {activeTab === 'settings' && (
            <SettingsPrivacy
              settings={settings}
              onUpdateSettings={handleUpdateSettings}
              pairedDevices={pairedDevices}
              onRemovePairedDevice={(id) =>
                setPairedDevices((prev) => prev.filter((d) => d.id !== id))
              }
              history={history}
              onClearHistory={() => setHistory([])}
            />
          )}
        </main>

        {/* Footer */}
        <footer className="text-center py-4 text-xs text-slate-500 border-t border-slate-800/60">
          GBZ Spy Camera — Ultimate Edition (`com.gbz.spycamera`) • Native Kotlin + Jetpack Compose + CameraX + MediaCodec + Wi-Fi Direct •{' '}
          <strong className="text-slate-300">Developed by Ghassan Bin Zia</strong>
        </footer>
      </div>
    </div>
  );
}

export default App;

import React from 'react';
import {
  CheckCircle2,
  Cpu,
  Download,
  GitBranch,
  KeyRound,
  Layers,
  Shield,
  Smartphone,
  Wifi,
} from 'lucide-react';

interface BuildGuideProps {
  onDownloadZip: () => void;
}

export const BuildGuide: React.FC<BuildGuideProps> = ({ onDownloadZip }) => {
  return (
    <div className="space-y-5">
      {/* Mobile-friendly GitHub Upload & APK Build */}
      <div className="glass-panel rounded-3xl p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-lg font-bold text-white flex items-center gap-2">
              <GitBranch className="w-5 h-5 text-blue-400" />
              Mobile-Friendly GitHub Actions APK Build Guide
            </h2>
            <p className="text-xs text-slate-400 mt-0.5">
              Build a signed Release & Debug Android APK 100% free using GitHub Actions (`ubuntu-latest` + Java 17 + Android SDK).
            </p>
          </div>
          <button
            onClick={onDownloadZip}
            className="px-4 py-2 rounded-xl bg-gradient-to-r from-blue-600 to-violet-600 hover:opacity-95 text-white text-xs font-bold flex items-center gap-2 cursor-pointer"
          >
            <Download className="w-4 h-4" />
            Download Complete Project (.zip)
          </button>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
          {[
            {
              step: '1. Download & Extract',
              desc: 'Tap Download Complete Project (.zip) above and extract GBZ-Spy-Camera-Android.zip on your phone or computer.',
            },
            {
              step: '2. Upload to GitHub',
              desc: 'Create a GitHub repo and upload all extracted files so .github/workflows/build-apk.yml sits at the repo root.',
            },
            {
              step: '3. Auto CI/CD Build',
              desc: 'Open the Actions tab. GitHub installs JDK 17 + Android SDK, runs unit tests, and executes assembleRelease & assembleDebug.',
            },
            {
              step: '4. Install APK',
              desc: 'Scroll to Artifacts in the finished workflow run and download GBZ-Spy-Camera-Release-APK onto both Android phones.',
            },
          ].map((item) => (
            <div key={item.step} className="rounded-2xl bg-slate-900/75 border border-slate-800 p-4 space-y-1.5">
              <div className="text-xs font-bold text-blue-400">{item.step}</div>
              <p className="text-xs text-slate-300 leading-relaxed">{item.desc}</p>
            </div>
          ))}
        </div>
      </div>

      {/* Wireless & Transport Architecture */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        <div className="glass-panel rounded-3xl p-5 space-y-3">
          <h3 className="text-base font-bold text-white flex items-center gap-2">
            <Wifi className="w-4 h-4 text-cyan-400" />
            Wireless Connection Priority & Protocol
          </h3>
          <div className="space-y-2 text-xs text-slate-300">
            <div className="p-3 rounded-xl bg-slate-900/70 border border-slate-800">
              <strong className="text-blue-300">1. Wi-Fi Direct (`WifiP2pManager`)</strong>
              <p className="text-slate-400 mt-1">
                Zero-router direct P2P discovery & group formation (`_gbzcam._tcp`), resolving the Group Owner IP for direct TCP/H.264 transmission.
              </p>
            </div>
            <div className="p-3 rounded-xl bg-slate-900/70 border border-slate-800">
              <strong className="text-cyan-300">2. Local Wi-Fi / Mobile Hotspot (`NsdManager`)</strong>
              <p className="text-slate-400 mt-1">
                Automatic mDNS discovery (`_gbzcam._tcp.`) when both phones share a Wi-Fi router or one phone’s mobile hotspot.
              </p>
            </div>
            <div className="p-3 rounded-xl bg-slate-900/70 border border-slate-800">
              <strong className="text-violet-300">3. Bluetooth Low Energy (`BleDiscoveryManager`)</strong>
              <p className="text-slate-400 mt-1">
                Broadcasts compact 6-byte IPv4+Port beacons under custom UUID for fast discovery; high-res H.264 video always travels over Wi-Fi.
              </p>
            </div>
          </div>
        </div>

        <div className="glass-panel rounded-3xl p-5 space-y-3">
          <h3 className="text-base font-bold text-white flex items-center gap-2">
            <Layers className="w-4 h-4 text-violet-400" />
            GBZ-RTP/TCP v1 Wire Format & Encoding
          </h3>
          <div className="rounded-xl bg-slate-950 border border-slate-800 p-3 font-mono text-[11px] text-cyan-300 overflow-x-auto">
            [2B MAGIC "GZ"] [1B TYPE] [1B FLAGS] [4B SEQ] [8B PTS_US] [4B LEN] [8B HMAC-SHA256] [AES-256-GCM PAYLOAD]
          </div>
          <ul className="space-y-2 text-xs text-slate-300">
            <li className="flex items-start gap-2">
              <Cpu className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
              <span>
                <strong>Zero-Copy CameraX → MediaCodec:</strong> CameraX feeds a GPU <code>COLOR_FormatSurface</code> directly into hardware H.264 AVC encoding with 1s IDR keyframes.
              </span>
            </li>
            <li className="flex items-start gap-2">
              <CheckCircle2 className="w-4 h-4 text-blue-400 shrink-0 mt-0.5" />
              <span>
                <strong>Adaptive Bitrate & Jitter Queue:</strong> 2-second RTT heartbeat pings scale encoder bitrate down on weak Wi-Fi; bounded viewer queue drops stale P-frames to avoid lag buildup.
              </span>
            </li>
            <li className="flex items-start gap-2">
              <KeyRound className="w-4 h-4 text-amber-400 shrink-0 mt-0.5" />
              <span>
                <strong>Production Keystore Secrets:</strong> Set <code>GBZ_KEYSTORE_BASE64</code>, <code>GBZ_KEYSTORE_PASSWORD</code>, <code>GBZ_KEY_ALIAS</code>, and <code>GBZ_KEY_PASSWORD</code> in GitHub Secrets for signed release APKs.
              </span>
            </li>
          </ul>
        </div>
      </div>

      {/* Android Version-Specific Permissions Table */}
      <div className="glass-panel rounded-3xl p-5 space-y-3">
        <h3 className="text-base font-bold text-white flex items-center gap-2">
          <Shield className="w-4 h-4 text-emerald-400" />
          Android Permissions & Environment Notes
        </h3>
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-2.5 text-xs">
          {[
            ['CAMERA', 'Requested strictly in Camera Device mode after user tap.'],
            ['NEARBY_WIFI_DEVICES', 'Android 13+ Wi-Fi Direct discovery with neverForLocation.'],
            ['ACCESS_FINE_LOCATION', 'Capped at maxSdkVersion="32" for Android 8–12 P2P/BLE.'],
            ['BLUETOOTH_SCAN / CONNECT / ADVERTISE', 'Android 12+ scoped BLE pairing beacon support.'],
            ['FOREGROUND_SERVICE_CAMERA', 'Required persistent notification while streaming live camera.'],
            ['POST_NOTIFICATIONS', 'Android 13+ notification visibility for Stop Streaming button.'],
          ].map(([perm, note]) => (
            <div key={perm} className="rounded-xl bg-slate-900/70 border border-slate-800 p-3">
              <div className="font-mono text-[11px] font-bold text-blue-300">{perm}</div>
              <div className="text-slate-400 mt-1">{note}</div>
            </div>
          ))}
        </div>
        <div className="rounded-xl bg-blue-950/30 border border-blue-500/30 p-3 text-xs text-blue-200 flex items-start gap-2">
          <Smartphone className="w-4 h-4 shrink-0 mt-0.5 text-blue-400" />
          <span>
            <strong>Honest Verification Note:</strong> Because this web preview container runs Node.js/Vite without a local Android SDK or JDK, APK compilation is performed cleanly via the included <code>.github/workflows/build-apk.yml</code> GitHub Actions workflow.
          </span>
        </div>
      </div>
    </div>
  );
};

import React, { useMemo, useState } from 'react';
import { Check, Copy, Download, FileCode2, Search } from 'lucide-react';
import { ANDROID_PROJECT_FILES } from '../data/androidProjectBundle';

export const AndroidExplorer: React.FC = () => {
  const [search, setSearch] = useState('');
  const [selectedPath, setSelectedPath] = useState(
    'app/src/main/java/com/gbz/spycamera/MainActivity.kt'
  );
  const [copied, setCopied] = useState(false);

  const filteredFiles = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return ANDROID_PROJECT_FILES;
    return ANDROID_PROJECT_FILES.filter(
      (f) => f.path.toLowerCase().includes(q) || f.content.toLowerCase().includes(q)
    );
  }, [search]);

  const selectedFile =
    ANDROID_PROJECT_FILES.find((f) => f.path === selectedPath) ?? ANDROID_PROJECT_FILES[0];

  const handleCopy = async () => {
    if (!selectedFile) return;
    await navigator.clipboard.writeText(selectedFile.content);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  const handleDownloadSingle = () => {
    if (!selectedFile) return;
    const blob = new Blob([selectedFile.content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = selectedFile.path.split('/').pop() || 'file.txt';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-4">
      {/* File Tree Sidebar */}
      <div className="lg:col-span-4 glass-panel rounded-3xl p-4 flex flex-col max-h-[760px]">
        <div className="flex items-center justify-between mb-3">
          <div>
            <h3 className="text-sm font-bold text-white">Android Project Source</h3>
            <p className="text-[11px] text-slate-400">
              {ANDROID_PROJECT_FILES.length} production files • com.gbz.spycamera
            </p>
          </div>
        </div>

        <div className="relative mb-3">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Filter Kotlin, Gradle, XML, YAML..."
            className="w-full pl-9 pr-3 py-2 rounded-xl bg-slate-950/90 border border-slate-800 text-xs text-slate-200 focus:outline-none focus:border-blue-500"
          />
        </div>

        <div className="overflow-y-auto space-y-1 pr-1 flex-1">
          {filteredFiles.map((file) => {
            const active = file.path === selectedFile?.path;
            return (
              <button
                key={file.path}
                onClick={() => setSelectedPath(file.path)}
                className={`w-full text-left px-2.5 py-2 rounded-xl text-xs font-mono flex items-center gap-2 transition cursor-pointer ${
                  active
                    ? 'bg-blue-600/25 border border-blue-500/50 text-blue-200'
                    : 'text-slate-400 hover:bg-slate-800/60 hover:text-slate-200 border border-transparent'
                }`}
              >
                <FileCode2 className="w-3.5 h-3.5 shrink-0 text-violet-400" />
                <span className="truncate">{file.path}</span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Code Viewer */}
      <div className="lg:col-span-8 glass-panel rounded-3xl p-4 flex flex-col max-h-[760px]">
        <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-800">
          <div className="font-mono text-xs text-cyan-300 truncate">{selectedFile?.path}</div>
          <div className="flex items-center gap-2">
            <button
              onClick={handleCopy}
              className="px-3 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-slate-200 flex items-center gap-1.5 cursor-pointer"
            >
              {copied ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
              {copied ? 'Copied' : 'Copy'}
            </button>
            <button
              onClick={handleDownloadSingle}
              className="px-3 py-1.5 rounded-xl bg-blue-600/20 border border-blue-500/40 hover:bg-blue-600/30 text-xs font-semibold text-blue-300 flex items-center gap-1.5 cursor-pointer"
            >
              <Download className="w-3.5 h-3.5" />
              Save File
            </button>
          </div>
        </div>

        <div className="overflow-auto flex-1 mt-3 rounded-2xl bg-[#040509] border border-slate-800/80 p-4">
          <pre className="text-xs leading-relaxed text-slate-200 font-mono whitespace-pre">
            {selectedFile?.content}
          </pre>
        </div>
      </div>
    </div>
  );
};

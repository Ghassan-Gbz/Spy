import JSZip from 'jszip';
import { ANDROID_PROJECT_FILES } from '../data/androidProjectBundle';

export async function downloadAndroidProjectZip(): Promise<{ fileCount: number; sizeKb: number }> {
  const zip = new JSZip();
  for (const file of ANDROID_PROJECT_FILES) {
    zip.file(file.path, file.content);
  }
  const blob = await zip.generateAsync({
    type: 'blob',
    compression: 'DEFLATE',
    compressionOptions: { level: 6 },
  });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = 'GBZ-Spy-Camera-Android.zip';
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 4000);
  return {
    fileCount: ANDROID_PROJECT_FILES.length,
    sizeKb: Math.round(blob.size / 1024),
  };
}

/**
 * 把用户上传的任意音频转成服务端唯一认得的格式：16kHz / 16bit / 单声道 PCM。
 *
 * 服务端（core/diagnostics/sample_data.py）只吃这种裸 PCM：M4A / MP3 之类的
 * 压缩容器既不能当 PCM 解析，也不能在服务端解码。浏览器自带解码器，所以转码
 * 放在前端做——用户录的 m4a、导出的 mp3 都能直接当测试音频用。
 */

export const TARGET_SAMPLE_RATE = 16000;
export const MAX_AUDIO_SECONDS = 10;
export const MAX_AUDIO_BYTES = TARGET_SAMPLE_RATE * 2 * MAX_AUDIO_SECONDS;

// 部分 Windows 系统把 .m4a 识别成空 MIME，只写 audio/* 会让文件在选择框里"消失"，
// 所以扩展名与 MIME 都列上。
export const AUDIO_ACCEPT = '.wav,.mp3,.m4a,.aac,.ogg,.opus,.webm,.flac,audio/*';

export const AUDIO_ERROR = {
  UNSUPPORTED: 'unsupported',
  DECODE_FAILED: 'decode-failed',
  EMPTY: 'empty',
  SILENT: 'silent',
};

export class AudioSampleError extends Error {
  constructor(code, message) {
    super(message || code);
    this.name = 'AudioSampleError';
    this.code = code;
  }
}

/** Float32 [-1,1] → Int16 PCM */
export function floatToPcm16(samples) {
  const output = new Int16Array(samples.length);
  for (let i = 0; i < samples.length; i += 1) {
    const value = Math.max(-1, Math.min(1, samples[i] || 0));
    output[i] = value < 0 ? Math.round(value * 0x8000) : Math.round(value * 0x7fff);
  }
  return output;
}

export function peakAmplitude(samples) {
  let peak = 0;
  for (let i = 0; i < samples.length; i += 1) {
    const value = Math.abs(samples[i] || 0);
    if (value > peak) peak = value;
  }
  return peak;
}

/** Int16 PCM → base64（分块，避免超长参数爆栈） */
export function int16ToBase64(pcm) {
  const bytes = new Uint8Array(pcm.buffer, pcm.byteOffset, pcm.byteLength);
  const chunkSize = 0x8000;
  let binary = '';
  for (let offset = 0; offset < bytes.length; offset += chunkSize) {
    const chunk = bytes.subarray(offset, offset + chunkSize);
    binary += String.fromCharCode.apply(null, chunk);
  }
  return btoa(binary);
}

export function secondsOfPcmBytes(bytes) {
  return bytes / (TARGET_SAMPLE_RATE * 2);
}

function getAudioContext() {
  if (typeof window === 'undefined') return null;
  return window.AudioContext || window.webkitAudioContext || null;
}

function getOfflineAudioContext() {
  if (typeof window === 'undefined') return null;
  return window.OfflineAudioContext || window.webkitOfflineAudioContext || null;
}

/**
 * 解码并转码一个音频文件。
 * @returns {Promise<{base64: string, durationMs: number, bytes: number, truncated: boolean, sourceDurationMs: number}>}
 */
export async function decodeAudioFile(file, options = {}) {
  if (!file) throw new AudioSampleError(AUDIO_ERROR.EMPTY, 'no file');
  const maxSeconds = options.maxSeconds || MAX_AUDIO_SECONDS;
  const AudioCtx = getAudioContext();
  const OfflineCtx = getOfflineAudioContext();
  if (!AudioCtx || !OfflineCtx || typeof file.arrayBuffer !== 'function') {
    throw new AudioSampleError(AUDIO_ERROR.UNSUPPORTED, 'AudioContext unavailable');
  }

  const read = await file.arrayBuffer();
  if (!read || read.byteLength === 0) {
    throw new AudioSampleError(AUDIO_ERROR.EMPTY, 'empty file');
  }

  const decodeContext = new AudioCtx();
  let decoded;
  try {
    // decodeAudioData 会 detach 传入的 buffer，传副本以便保留原始 File。
    decoded = await new Promise((resolve, reject) => {
      const pending = decodeContext.decodeAudioData(read.slice(0), resolve, reject);
      if (pending && typeof pending.then === 'function') pending.then(resolve, reject);
    });
  } catch (err) {
    throw new AudioSampleError(AUDIO_ERROR.DECODE_FAILED, (err && err.message) || 'decode failed');
  } finally {
    if (typeof decodeContext.close === 'function') decodeContext.close();
  }

  if (!decoded || !decoded.length) {
    throw new AudioSampleError(AUDIO_ERROR.EMPTY, 'decoded empty');
  }

  const sourceDurationMs = Math.round(decoded.duration * 1000);
  const useSeconds = Math.min(decoded.duration, maxSeconds);
  const frames = Math.max(1, Math.round(useSeconds * TARGET_SAMPLE_RATE));

  // 交给 OfflineAudioContext 完成重采样 + 降混（源音频可能是 24k/48k/立体声）。
  const offline = new OfflineCtx(1, frames, TARGET_SAMPLE_RATE);
  const source = offline.createBufferSource();
  source.buffer = decoded;
  source.connect(offline.destination);
  source.start(0);
  const rendered = await offline.startRendering();
  const samples = rendered.getChannelData(0);

  if (!samples.length || peakAmplitude(samples) < 0.004) {
    throw new AudioSampleError(AUDIO_ERROR.SILENT, 'audio is silent');
  }

  const pcm = floatToPcm16(samples);
  return {
    base64: int16ToBase64(pcm),
    durationMs: Math.round((pcm.length / TARGET_SAMPLE_RATE) * 1000),
    bytes: pcm.byteLength,
    truncated: decoded.duration > maxSeconds + 0.05,
    sourceDurationMs,
  };
}

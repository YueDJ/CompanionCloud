import { describe, it, expect } from 'vitest';
import {
  AUDIO_ERROR,
  AudioSampleError,
  MAX_AUDIO_BYTES,
  MAX_AUDIO_SECONDS,
  TARGET_SAMPLE_RATE,
  decodeAudioFile,
  floatToPcm16,
  int16ToBase64,
  peakAmplitude,
  secondsOfPcmBytes,
} from '../src/utils/audioSample.js';

describe('audioSample', () => {
  it('converts float samples to 16-bit PCM with clamping', () => {
    const pcm = floatToPcm16(new Float32Array([0, 0.5, -0.5, 1, -1, 2, -2]));
    expect(Array.from(pcm)).toEqual([0, 16384, -16384, 32767, -32768, 32767, -32768]);
  });

  it('encodes PCM as base64 that decodes back to the same bytes', () => {
    const pcm = floatToPcm16(new Float32Array([0.25, -0.25, 0.75]));
    const base64 = int16ToBase64(pcm);
    const bytes = Uint8Array.from(atob(base64), (char) => char.charCodeAt(0));
    expect(Array.from(bytes)).toEqual(Array.from(new Uint8Array(pcm.buffer)));
  });

  it('keeps the 10 second ceiling in sync with the server', () => {
    // core/diagnostics/sample_data.py: MAX_AUDIO_BYTES = 16000 * 2 * 10
    expect(MAX_AUDIO_BYTES).toBe(TARGET_SAMPLE_RATE * 2 * MAX_AUDIO_SECONDS);
    expect(MAX_AUDIO_BYTES).toBe(320000);
  });

  it('turns PCM byte counts into seconds', () => {
    expect(secondsOfPcmBytes(32000)).toBe(1);
    expect(secondsOfPcmBytes(MAX_AUDIO_BYTES)).toBe(MAX_AUDIO_SECONDS);
  });

  it('computes the peak amplitude used for the silence check', () => {
    expect(peakAmplitude(new Float32Array([0, -0.4, 0.2]))).toBeCloseTo(0.4);
    expect(peakAmplitude(new Float32Array([]))).toBe(0);
  });

  it('reports a usable error code when nothing was selected', async () => {
    await expect(decodeAudioFile(null)).rejects.toBeInstanceOf(AudioSampleError);
    await expect(decodeAudioFile(null)).rejects.toMatchObject({ code: AUDIO_ERROR.EMPTY });
  });

  it('reports unsupported when the environment cannot decode audio', async () => {
    const file = { name: 'a.m4a', size: 10, arrayBuffer: async () => new ArrayBuffer(10) };
    await expect(decodeAudioFile(file)).rejects.toMatchObject({
      code: AUDIO_ERROR.UNSUPPORTED,
    });
  });
});

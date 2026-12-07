import Vue from 'vue';
import { parseComponent } from 'vue-template-compiler';
import { afterEach, describe, expect, it, vi } from 'vitest';
import source from '../src/components/ModelTestDialog.vue?raw';

// 单测环境没有 Vue SFC 插件：取真实组件的 script，去掉 import 后注入桩依赖，
// 保留 Vue 的响应式，从而验证"上传音频"这条链路的真实逻辑。
const script = parseComponent(source).script.content
  // 多行 import 也要一起去掉，依赖由下面的 new Function 注入
  .replace(/^import\b[\s\S]*?from\s+['"][^'"]+['"];$/gm, '')
  .replace('export default', 'return');

function makeVm(overrides = {}) {
  const decodeAudioFile = overrides.decodeAudioFile
    || vi.fn().mockResolvedValue({
      base64: 'UElDTQ==',
      durationMs: 4100,
      bytes: 132160,
      truncated: false,
      sourceDurationMs: 4100,
    });
  const Api = overrides.Api || {
    model: { testModel: vi.fn().mockResolvedValue({ success: true, message: '识别结果：你好', latencyMs: 12 }) },
  };
  const component = new Function(
    'Api',
    'formatFileSize',
    'AUDIO_ACCEPT',
    'AUDIO_ERROR',
    'MAX_AUDIO_SECONDS',
    'decodeAudioFile',
    script,
  )(Api, (bytes) => `${Math.round(bytes / 1024)} KB`, '.wav,audio/*', {
    UNSUPPORTED: 'unsupported',
    DECODE_FAILED: 'decode-failed',
    EMPTY: 'empty',
    SILENT: 'silent',
  }, 10, decodeAudioFile);

  const vm = new Vue({
    ...component,
    propsData: { visible: true, modelType: 'asr', modelId: 7, modelName: 'asr-1' },
  });
  vm.$t = (key, params) => (params ? `${key}:${JSON.stringify(params)}` : key);
  vm.AudioApi = Api;
  return { vm, Api, decodeAudioFile };
}

function audioFile(name = 'record.m4a', size = 512000) {
  return new File([new Uint8Array(8)], name, { type: 'audio/mp4' });
}

afterEach(() => {
  vi.clearAllMocks();
});

describe('model test dialog audio upload', () => {
  it('blocks the test until an uploaded file is decoded', async () => {
    const { vm } = makeVm();
    vm.audioMode = 'upload';
    expect(vm.canRun).toBe(false);
    expect(vm.showAudioPendingHint).toBe(true);

    const file = audioFile();
    await vm.loadAudio(file);
    expect(vm.audioStatus).toBe('ready');
    expect(vm.canRun).toBe(true);
    expect(vm.audioMetaText).toContain('modelConfig.testDialog.audioMeta');
    expect(vm.audioMetaText).toContain('"duration":"4.1"');
  });

  it('sends the decoded PCM and reports what was sent', async () => {
    const { vm, Api } = makeVm();
    vm.audioMode = 'upload';
    await vm.loadAudio(audioFile());

    await vm.runTest();

    expect(Api.model.testModel).toHaveBeenCalledTimes(1);
    const [, payload] = Api.model.testModel.mock.calls[0];
    expect(payload.audioBase64).toBe('UElDTQ==');
    expect(vm.result.success).toBe(true);
    expect(vm.result.sentAudioText).toContain('modelConfig.testDialog.sentAudio');
  });

  it('never sends a file that failed to decode', async () => {
    const decodeAudioFile = vi.fn().mockRejectedValue({ code: 'silent' });
    const { vm, Api } = makeVm({ decodeAudioFile });
    vm.audioMode = 'upload';
    await vm.loadAudio(audioFile());

    expect(vm.audioStatus).toBe('error');
    expect(vm.audioErrorKey).toBe('modelConfig.testDialog.audioSilent');
    expect(vm.canRun).toBe(false);
    await vm.runTest();
    expect(Api.model.testModel).not.toHaveBeenCalled();
  });

  it('falls back to the built-in sample when upload mode is off', async () => {
    const { vm } = makeVm();
    vm.audioMode = 'upload';
    await vm.loadAudio(audioFile());
    vm.audioMode = 'builtin';

    expect(vm.buildPayload().audioBase64).toBe('');
    expect(vm.canRun).toBe(true);
  });

  it('clears the upload after removing the file', async () => {
    const { vm } = makeVm();
    vm.audioMode = 'upload';
    await vm.loadAudio(audioFile());
    vm.clearAudio();
    expect(vm.audioStatus).toBe('idle');
    expect(vm.audioBase64).toBe('');
    expect(vm.canRun).toBe(false);
    expect(vm.buildPayload().audioBase64).toBe('');
  });

  it('notes when only the first 10 seconds were kept', async () => {
    const decodeAudioFile = vi.fn().mockResolvedValue({
      base64: 'UElDTQ==',
      durationMs: 10000,
      bytes: 320000,
      truncated: true,
      sourceDurationMs: 31000,
    });
    const { vm } = makeVm({ decodeAudioFile });
    vm.audioMode = 'upload';
    await vm.loadAudio(audioFile());
    expect(vm.audioMetaText).toContain('modelConfig.testDialog.audioTruncated');
  });
});

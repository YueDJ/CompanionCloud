<template>
  <el-dialog
    :visible.sync="dialogVisible"
    width="600px"
    custom-class="model-test-dialog"
    append-to-body
    :close-on-click-modal="false"
    :before-close="beforeClose"
  >
    <template slot="title">
      <span>{{ $t("modelConfig.testDialog.title") }}</span>
      <span class="model-test-dialog__sub">{{ modelName }}</span>
    </template>

    <div class="model-test-dialog__body">
      <div v-if="isTextType" class="model-test-dialog__item">
        <label class="model-test-dialog__label">
          <span class="model-test-dialog__star">*</span>{{ textLabel }}
        </label>
        <el-input
          v-model="text"
          type="textarea"
          :rows="4"
          resize="vertical"
        />
      </div>

      <template v-if="modelType === 'vllm'">
        <div class="model-test-dialog__item">
          <label class="model-test-dialog__label">
            <span class="model-test-dialog__star">*</span>{{ $t("modelConfig.testDialog.testImage") }}
          </label>
          <el-radio-group v-model="imageMode" class="model-test-dialog__radio">
            <el-radio label="builtin">{{ $t("modelConfig.testDialog.builtinImage") }}</el-radio>
            <el-radio label="upload">{{ $t("modelConfig.testDialog.uploadImage") }}</el-radio>
          </el-radio-group>
          <el-upload
            v-if="imageMode === 'upload'"
            class="model-test-dialog__upload"
            :auto-upload="false"
            :show-file-list="false"
            accept="image/*"
            :on-change="handleImageChange"
          >
            <el-button size="mini">{{ $t("modelConfig.testDialog.uploadImage") }}</el-button>
          </el-upload>
        </div>
        <div class="model-test-dialog__item">
          <label class="model-test-dialog__label">
            <span class="model-test-dialog__star">*</span>{{ $t("modelConfig.testDialog.testQuestion") }}
          </label>
          <el-input
            v-model="question"
            type="textarea"
            :rows="3"
            resize="vertical"
          />
        </div>
      </template>

      <template v-if="isAudioType">
        <div class="model-test-dialog__item">
          <label class="model-test-dialog__label">
            <span class="model-test-dialog__star">*</span>{{ $t("modelConfig.testDialog.testAudio") }}
          </label>
          <el-radio-group v-model="audioMode" class="model-test-dialog__radio">
            <el-radio label="builtin">{{ builtinAudioLabel }}</el-radio>
            <el-radio label="upload">{{ $t("modelConfig.testDialog.uploadAudio") }}</el-radio>
          </el-radio-group>

          <p v-if="audioMode === 'builtin'" class="model-test-dialog__hint">
            {{ $t("modelConfig.testDialog.builtinAudioHint") }}
          </p>

          <div v-else class="model-test-dialog__uploader">
            <input
              ref="audioInput"
              class="model-test-dialog__file-input"
              type="file"
              :accept="audioAccept"
              @change="handleAudioChange"
            >
            <el-button size="mini" icon="el-icon-folder-opened" @click="pickAudio">
              {{ audioMeta ? $t("modelConfig.testDialog.audioReplace") : $t("modelConfig.testDialog.audioPick") }}
            </el-button>
            <span class="model-test-dialog__hint model-test-dialog__hint--inline">
              {{ $t("modelConfig.testDialog.audioHintFormat") }}
            </span>

            <div
              v-if="audioStatus !== 'idle'"
              class="model-test-dialog__file"
              :class="`is-${audioStatus}`"
            >
              <i class="model-test-dialog__file-icon" :class="audioStatusIcon" />
              <div class="model-test-dialog__file-main">
                <div class="model-test-dialog__file-name">{{ audioFileName }}</div>
                <div class="model-test-dialog__file-meta">{{ audioMetaText }}</div>
              </div>
              <div v-if="audioStatus === 'ready'" class="model-test-dialog__file-actions">
                <el-button type="text" size="mini" @click="togglePreview">
                  {{ previewing ? $t("modelConfig.testDialog.audioStopPreview") : $t("modelConfig.testDialog.audioPreview") }}
                </el-button>
                <el-button type="text" size="mini" class="is-danger" @click="clearAudio">
                  {{ $t("modelConfig.testDialog.audioRemove") }}
                </el-button>
              </div>
            </div>

            <audio
              ref="audioPreview"
              class="model-test-dialog__audio"
              :src="previewUrl"
              @play="previewing = true"
              @pause="previewing = false"
              @ended="previewing = false"
            />
          </div>
        </div>
      </template>

      <div v-if="showAudioPendingHint" class="model-test-dialog__hint model-test-dialog__hint--warn">
        {{ $t("modelConfig.testDialog.audioNeedFile") }}
      </div>

      <div v-if="running" class="model-test-dialog__loading">
        <i class="el-icon-loading" />
        <span>{{ $t("modelConfig.testDialog.testing") }}</span>
      </div>

      <div v-if="result" class="model-test-dialog__result" :class="result.success ? 'is-pass' : 'is-fail'">
        <div class="model-test-dialog__result-head">
          <span class="model-test-dialog__result-icon">
            <i :class="result.success ? 'el-icon-check' : 'el-icon-close'" />
          </span>
          <span>{{ result.success ? $t("modelConfig.testDialog.pass") : $t("modelConfig.testDialog.fail") }}</span>
          <span class="model-test-dialog__duration">
            {{ $t("modelConfig.testDialog.duration", { latency: result.latencyMs }) }}
          </span>
        </div>
        <div class="model-test-dialog__result-body" :class="{ 'is-error': !result.success }">
          {{ result.message }}
        </div>
        <div v-if="result.sentAudioText" class="model-test-dialog__sent">
          {{ result.sentAudioText }}
        </div>
      </div>
    </div>

    <div slot="footer" class="model-test-dialog__footer">
      <el-button @click="handleCancel">{{ $t("common.cancel") }}</el-button>
      <el-button type="primary" :loading="running" :disabled="!canRun" @click="runTest">
        {{ running ? $t("modelConfig.testDialog.testing") : (result ? $t("modelConfig.testDialog.retest") : $t("modelConfig.testDialog.start")) }}
      </el-button>
    </div>
  </el-dialog>
</template>

<script>
import Api from "@/apis/api";
import { formatFileSize } from "@/utils/format";
import {
  AUDIO_ACCEPT,
  AUDIO_ERROR,
  MAX_AUDIO_SECONDS,
  decodeAudioFile,
} from "@/utils/audioSample";

const TEXT_TYPE = ["llm", "intent", "tts", "memory", "rag"];
const AUDIO_TYPE = ["asr", "vad"];
const DEFAULT_TEXT_KEY = {
  llm: "modelConfig.testDialog.defaultLlm",
  intent: "modelConfig.testDialog.defaultIntent",
  tts: "modelConfig.testDialog.defaultTts",
  memory: "modelConfig.testDialog.defaultMemory",
  rag: "modelConfig.testDialog.defaultRag",
};
const TEXT_LABEL_KEY = {
  tts: "modelConfig.testDialog.testText",
  memory: "modelConfig.testDialog.query",
  rag: "modelConfig.testDialog.query",
};
const AUDIO_ERROR_KEY = {
  [AUDIO_ERROR.DECODE_FAILED]: "modelConfig.testDialog.audioDecodeFailed",
  [AUDIO_ERROR.UNSUPPORTED]: "modelConfig.testDialog.audioDecodeFailed",
  [AUDIO_ERROR.SILENT]: "modelConfig.testDialog.audioSilent",
  [AUDIO_ERROR.EMPTY]: "modelConfig.testDialog.audioEmpty",
};

export default {
  name: "ModelTestDialog",
  props: {
    visible: { type: Boolean, default: false },
    modelId: { type: [String, Number], default: "" },
    modelName: { type: String, default: "" },
    modelType: { type: String, default: "" },
  },
  data() {
    return {
      dialogVisible: this.visible,
      text: "",
      question: "",
      imageMode: "builtin",
      audioMode: "builtin",
      imageBase64: "",
      audioBase64: "",
      audioStatus: "idle", // idle | decoding | ready | error
      audioErrorKey: "",
      audioMeta: null,
      audioFileName: "",
      previewUrl: "",
      previewing: false,
      running: false,
      result: null,
      audioAccept: AUDIO_ACCEPT,
    };
  },
  computed: {
    isTextType() {
      return TEXT_TYPE.includes(this.modelType);
    },
    isAudioType() {
      return AUDIO_TYPE.includes(this.modelType);
    },
    textLabel() {
      return this.$t(TEXT_LABEL_KEY[this.modelType] || "modelConfig.testDialog.testInput");
    },
    builtinAudioLabel() {
      const key = this.modelType === "vad"
        ? "modelConfig.testDialog.builtinAudioVad"
        : "modelConfig.testDialog.builtinAudioAsr";
      return this.$t(key);
    },
    audioStatusIcon() {
      if (this.audioStatus === "decoding") return "el-icon-loading";
      if (this.audioStatus === "error") return "el-icon-circle-close";
      return "el-icon-circle-check";
    },
    audioMetaText() {
      if (this.audioStatus === "decoding") {
        return this.$t("modelConfig.testDialog.audioDecoding");
      }
      if (this.audioStatus === "error") {
        return this.$t(this.audioErrorKey || "modelConfig.testDialog.audioDecodeFailed");
      }
      if (!this.audioMeta) return "";
      const text = this.$t("modelConfig.testDialog.audioMeta", {
        duration: (this.audioMeta.durationMs / 1000).toFixed(1),
        sourceSize: formatFileSize(this.audioMeta.sourceSize),
        pcmSize: formatFileSize(this.audioMeta.bytes),
      });
      if (!this.audioMeta.truncated) return text;
      return `${text} ${this.$t("modelConfig.testDialog.audioTruncated", { limit: MAX_AUDIO_SECONDS })}`;
    },
    audioReady() {
      return this.audioStatus === "ready" && !!this.audioBase64;
    },
    showAudioPendingHint() {
      return this.isAudioType && this.audioMode === "upload" && this.audioStatus === "idle";
    },
    canRun() {
      if (this.running) return false;
      if (this.isAudioType && this.audioMode === "upload") return this.audioReady;
      return true;
    },
  },
  watch: {
    visible(val) {
      this.dialogVisible = val;
      if (val) this.reset();
    },
    dialogVisible(val) {
      if (!val) this.$emit("update:visible", false);
    },
  },
  beforeDestroy() {
    this.releasePreview();
  },
  methods: {
    beforeClose(done) {
      this.reset();
      done();
    },
    handleCancel() {
      this.dialogVisible = false;
    },
    reset() {
      this.text = DEFAULT_TEXT_KEY[this.modelType] ? this.$t(DEFAULT_TEXT_KEY[this.modelType]) : "";
      this.question = this.$t("modelConfig.testDialog.defaultImageQuestion");
      this.imageMode = "builtin";
      this.audioMode = "builtin";
      this.imageBase64 = "";
      this.clearAudio();
      this.result = null;
      this.running = false;
    },
    handleImageChange(file) {
      this.readAsBase64(file && file.raw, "imageBase64");
    },
    readAsBase64(file, field) {
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        this[field] = String(reader.result || "").split(",")[1] || "";
      };
      reader.readAsDataURL(file);
    },
    pickAudio() {
      const input = this.$refs.audioInput;
      if (input) input.click();
    },
    handleAudioChange(event) {
      const input = event && event.target;
      const file = input && input.files && input.files[0];
      // 允许重复选择同一个文件
      if (input) input.value = "";
      if (file) this.loadAudio(file);
    },
    async loadAudio(file) {
      this.releasePreview();
      this.audioBase64 = "";
      this.audioMeta = null;
      this.audioErrorKey = "";
      this.audioFileName = file.name;
      this.previewUrl = typeof URL !== "undefined" && URL.createObjectURL ? URL.createObjectURL(file) : "";
      this.audioStatus = "decoding";
      try {
        const sample = await decodeAudioFile(file);
        this.audioBase64 = sample.base64;
        this.audioMeta = {
          durationMs: sample.durationMs,
          bytes: sample.bytes,
          sourceSize: file.size,
          truncated: sample.truncated,
        };
        this.audioStatus = "ready";
      } catch (err) {
        this.audioStatus = "error";
        this.audioErrorKey = AUDIO_ERROR_KEY[err && err.code] || "modelConfig.testDialog.audioDecodeFailed";
      }
    },
    clearAudio() {
      this.releasePreview();
      this.audioBase64 = "";
      this.audioMeta = null;
      this.audioErrorKey = "";
      this.audioFileName = "";
      this.audioStatus = "idle";
      this.previewing = false;
    },
    releasePreview() {
      if (this.previewUrl && typeof URL !== "undefined" && URL.revokeObjectURL) {
        URL.revokeObjectURL(this.previewUrl);
      }
      this.previewUrl = "";
    },
    togglePreview() {
      const player = this.$refs.audioPreview;
      if (!player || !this.previewUrl) return;
      if (this.previewing) {
        player.pause();
        player.currentTime = 0;
        return;
      }
      player.play().catch(() => {
        this.previewing = false;
      });
    },
    sentAudioText() {
      if (!this.isAudioType || this.audioMode !== "upload" || !this.audioMeta) return "";
      return this.$t("modelConfig.testDialog.sentAudio", {
        size: formatFileSize(this.audioMeta.bytes),
      });
    },
    buildPayload() {
      if (this.isTextType) {
        return { text: this.text, imageBase64: "", audioBase64: "" };
      }
      if (this.modelType === "vllm") {
        return {
          text: this.question,
          imageBase64: this.imageMode === "upload" ? this.imageBase64 : "",
          audioBase64: "",
        };
      }
      return {
        text: "",
        imageBase64: "",
        audioBase64: this.audioMode === "upload" ? this.audioBase64 : "",
      };
    },
    async runTest() {
      if (this.running || !this.canRun) return;
      this.running = true;
      this.result = null;
      const sentAudioText = this.sentAudioText();
      try {
        const data = await Api.model.testModel(this.modelId, this.buildPayload());
        this.result = {
          success: !!(data && data.success),
          message: (data && data.message) || "",
          latencyMs: Number((data && data.latencyMs) || 0),
          sentAudioText,
        };
      } catch (err) {
        this.result = {
          success: false,
          message: (err && err.message) || this.$t("modelConfig.testDialog.networkError"),
          latencyMs: Number((err && err.latencyMs) || 0),
          sentAudioText,
        };
      } finally {
        this.running = false;
        // 无论成功失败都刷新列表状态，避免 LED 卡在"测试中"
        this.$emit("finished");
      }
    },
  },
};
</script>

<style lang="scss">
.el-dialog.model-test-dialog {
  border-radius: 10px;
  overflow: hidden;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
  margin: 5vh auto !important;
}
.model-test-dialog {
  .el-dialog__header {
    padding: 16px 20px 12px;
    background: linear-gradient(135deg, #e2eeff, #edeafe);
    text-align: left;
  }
  .el-dialog__title {
    font-size: 16px;
    font-weight: 600;
    color: #1a1a1a;
  }
  .el-dialog__body {
    padding: 20px 22px;
    max-height: calc(100vh - 220px);
    overflow-y: auto;
  }
  .el-dialog__footer {
    padding: 14px 22px;
    border-top: 1px solid #ebeef5;
  }
  &__sub {
    margin-left: 10px;
    font-size: 12px;
    font-weight: 400;
    color: #7f8b9f;
  }
  &__item + &__item {
    margin-top: 18px;
  }
  &__label {
    display: block;
    margin-bottom: 8px;
    font-size: 13px;
    font-weight: 500;
    color: #606266;
  }
  &__star {
    margin-right: 2px;
    color: #fd5b63;
  }
  &__radio {
    display: flex;
    flex-wrap: wrap;
    gap: 18px;
  }
  &__upload {
    margin-top: 10px;
  }
  &__hint {
    margin: 8px 0 0;
    font-size: 12px;
    line-height: 1.6;
    color: #909399;
  }
  &__hint--inline {
    margin-left: 10px;
  }
  &__hint--warn {
    color: #e6a23c;
  }
  &__uploader {
    margin-top: 10px;
  }
  &__file-input {
    display: none;
  }
  &__audio {
    display: none;
  }
  &__file {
    display: flex;
    align-items: center;
    gap: 10px;
    margin-top: 10px;
    padding: 10px 12px;
    border: 1px solid #e4e7ed;
    border-radius: 6px;
    background: #fafbfe;
    font-size: 12px;
  }
  &__file.is-ready {
    border-color: #c2e7dd;
    background: #f4fbf9;
  }
  &__file.is-error {
    border-color: #f5c6c8;
    background: #fef6f6;
  }
  &__file-icon {
    font-size: 16px;
    color: #909399;
  }
  &__file.is-ready &__file-icon {
    color: #39b89a;
  }
  &__file.is-error &__file-icon {
    color: #fd5b63;
  }
  &__file-main {
    flex: 1;
    min-width: 0;
  }
  &__file-name {
    font-size: 13px;
    color: #303133;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  &__file-meta {
    margin-top: 2px;
    color: #7f8b9f;
    word-break: break-word;
  }
  &__file.is-error &__file-meta {
    color: #c45656;
  }
  &__file-actions {
    flex-shrink: 0;
    white-space: nowrap;
  }
  &__file-actions .is-danger {
    color: #fd5b63;
  }
  &__loading {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 10px;
    padding: 26px 0;
    color: #606266;
    font-size: 13px;
  }
  &__result {
    margin-top: 18px;
    border: 1px solid #ebeef5;
    border-radius: 6px;
    padding: 16px;
  }
  &__result-head {
    display: flex;
    align-items: center;
    gap: 9px;
    margin-bottom: 12px;
    font-size: 14px;
    font-weight: 600;
  }
  &__result-icon {
    width: 22px;
    height: 22px;
    border-radius: 50%;
    color: #fff;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 13px;
  }
  .model-test-dialog__result.is-pass .model-test-dialog__result-head {
    color: #39b89a;
  }
  .model-test-dialog__result.is-pass .model-test-dialog__result-icon {
    background: #39b89a;
  }
  .model-test-dialog__result.is-fail .model-test-dialog__result-head {
    color: #fd5b63;
  }
  .model-test-dialog__result.is-fail .model-test-dialog__result-icon {
    background: #fd5b63;
  }
  &__duration {
    margin-left: auto;
    font-size: 12px;
    font-weight: 400;
    color: #7f8b9f;
  }
  &__result-body {
    padding: 12px 14px;
    border-radius: 4px;
    background: #f8faff;
    color: #606266;
    font-size: 13px;
    line-height: 1.8;
    white-space: pre-wrap;
    word-break: break-word;
    max-height: 180px;
    overflow-y: auto;
  }
  &__result-body.is-error {
    background: #fff5f5;
    color: #c45656;
  }
  &__sent {
    margin-top: 10px;
    font-size: 12px;
    color: #7f8b9f;
  }
}
</style>

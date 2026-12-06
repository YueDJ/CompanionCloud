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
          <el-upload
            v-if="audioMode === 'upload'"
            class="model-test-dialog__upload"
            :auto-upload="false"
            :show-file-list="false"
            accept="audio/*"
            :on-change="handleAudioChange"
          >
            <el-button size="mini">{{ $t("modelConfig.testDialog.uploadAudio") }}</el-button>
          </el-upload>
        </div>
      </template>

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
      </div>
    </div>

    <div slot="footer" class="model-test-dialog__footer">
      <el-button @click="handleCancel">{{ $t("common.cancel") }}</el-button>
      <el-button type="primary" :loading="running" @click="runTest">
        {{ running ? $t("modelConfig.testDialog.testing") : (result ? $t("modelConfig.testDialog.retest") : $t("modelConfig.testDialog.start")) }}
      </el-button>
    </div>
  </el-dialog>
</template>

<script>
import Api from "@/apis/api";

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
      running: false,
      result: null,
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
      this.audioBase64 = "";
      this.result = null;
      this.running = false;
    },
    handleImageChange(file) {
      this.readAsBase64(file && file.raw, "imageBase64");
    },
    handleAudioChange(file) {
      this.readAsBase64(file && file.raw, "audioBase64");
    },
    readAsBase64(file, field) {
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        this[field] = String(reader.result || "").split(",")[1] || "";
      };
      reader.readAsDataURL(file);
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
      if (this.running) return;
      this.running = true;
      this.result = null;
      try {
        const data = await Api.model.testModel(this.modelId, this.buildPayload());
        this.result = {
          success: !!(data && data.success),
          message: (data && data.message) || "",
          latencyMs: Number((data && data.latencyMs) || 0),
        };
      } catch (err) {
        this.result = {
          success: false,
          message: (err && err.message) || this.$t("modelConfig.testDialog.networkError"),
          latencyMs: Number((err && err.latencyMs) || 0),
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
}
</style>

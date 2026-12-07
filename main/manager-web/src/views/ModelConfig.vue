<template>
  <div class="welcome">
    <HeaderBar />

    <div class="page">
      <!-- 页面标题 -->
      <div class="page-head">
        <h1 class="page-title">{{ $t("modelConfig.pageTitle") }}</h1>
      </div>

      <!-- 模型类型切换 -->
      <div class="type-tabs" role="tablist">
        <button
          v-for="tab in tabs"
          :key="tab.key"
          type="button"
          role="tab"
          class="tab"
          :class="{ active: activeTab === tab.key }"
          :aria-selected="activeTab === tab.key"
          @click="handleMenuSelect(tab.key)"
        >
          <span class="tab-txt">{{ $t("modelConfig." + tab.key) }}</span>
          <span class="tab-abbr">{{ tab.abbr }}</span>
        </button>
      </div>

      <!-- 工具栏 -->
      <div class="toolbar">
        <div class="search">
          <i class="el-icon-search search-ico"></i>
          <input
            v-model="search"
            class="search-input"
            type="text"
            :placeholder="$t('modelConfig.searchPlaceholder')"
            @keyup.enter="handleSearch"
          />
          <button
            v-if="search"
            type="button"
            class="search-clear"
            @click="clearSearch"
          >
            <i class="el-icon-close"></i>
          </button>
          <button type="button" class="search-btn" @click="handleSearch">
            {{ $t("modelConfig.search") }}
          </button>
        </div>
        <button type="button" class="btn-primary" @click="addModel">
          <i class="el-icon-plus"></i>
          {{ $t("modelConfig.addModel") }}
        </button>
      </div>

      <!-- 表格 -->
      <div class="surface">
        <el-table
          ref="modelTable"
          class="model-table"
          style="width: 100%"
          v-loading="loading"
          :element-loading-text="$t('modelConfig.loading')"
          element-loading-spinner="el-icon-loading"
          element-loading-background="rgba(255, 255, 255, 0.7)"
          :data="modelList"
          :empty-text="$t('modelConfig.emptyText')"
          @selection-change="handleSelectionChange"
        >
          <el-table-column type="selection" :width="colW.sel" align="center" />

          <el-table-column
            :label="$t('modelConfig.modelId')"
            prop="id"
            :width="colW.id"
          >
            <template slot-scope="scope">
              <span class="cell-id" :title="scope.row.id">{{ scope.row.id }}</span>
            </template>
          </el-table-column>

          <el-table-column
            :label="$t('modelConfig.modelName')"
            prop="modelName"
            :width="colW.name"
          >
            <template slot-scope="scope">
              <div class="cell-name">
                <span class="name-txt" :title="scope.row.modelName">
                  {{ scope.row.modelName }}
                </span>
                <span v-if="scope.row.isDefault === 1" class="badge-default">
                  {{ $t("modelConfig.defaultTag") }}
                </span>
              </div>
            </template>
          </el-table-column>

          <el-table-column
            :label="$t('modelConfig.testStatus')"
            :width="colW.status"
          >
            <template slot-scope="scope">
              <div class="cell-status">
                <span
                  class="dot"
                  :class="scope.row.lastTestStatus || 'none'"
                ></span>
                <div class="status-copy">
                  <span
                    class="status-main"
                    :class="scope.row.lastTestStatus || 'none'"
                  >
                    {{
                      $t(
                        "modelConfig.test.state." +
                          (scope.row.lastTestStatus || "none")
                      )
                    }}
                  </span>
                  <span v-if="testTimeText(scope.row)" class="status-sub">
                    {{ testTimeText(scope.row) }}
                  </span>
                </div>
              </div>
            </template>
          </el-table-column>

          <el-table-column
            v-if="showProvider"
            :label="$t('modelConfig.provider')"
            :width="colW.provider"
          >
            <template slot-scope="scope">
              <span class="cell-provider" :title="scope.row.configJson.type">
                {{ scope.row.configJson.type || $t("modelConfig.unknown") }}
              </span>
            </template>
          </el-table-column>

          <el-table-column
            :label="$t('modelConfig.enabled')"
            :width="colW.enabled"
            align="center"
          >
            <template slot-scope="scope">
              <div class="sw-wrap">
                <el-tooltip
                  :disabled="!(scope.row.isDefault === 1 && scope.row.isEnabled === 1)"
                  :content="$t('modelConfig.defaultModelCannotDisable')"
                  placement="top"
                  effect="dark"
                >
                  <button
                    type="button"
                    class="tg"
                    :class="{
                      on: scope.row.isEnabled === 1,
                      lock: scope.row.isDefault === 1 && scope.row.isEnabled === 1,
                    }"
                    :disabled="scope.row.isDefault === 1 && scope.row.isEnabled === 1"
                    @click="toggleEnabled(scope.row)"
                  >
                    <span class="tg-dot"></span>
                  </button>
                </el-tooltip>
                <i
                  v-if="scope.row.isDefault === 1 && scope.row.isEnabled === 1"
                  class="el-icon-lock sw-lock"
                ></i>
              </div>
            </template>
          </el-table-column>

          <el-table-column
            :label="$t('modelConfig.defaultTag')"
            :width="colW.isDefault"
            align="center"
          >
            <template slot-scope="scope">
              <button
                type="button"
                class="tg"
                :class="{ on: scope.row.isDefault === 1 }"
                @click="toggleDefault(scope.row)"
              >
                <span class="tg-dot"></span>
              </button>
            </template>
          </el-table-column>

          <el-table-column
            v-if="supportsSpaceAvailability"
            :label="$t('modelConfig.spaceUsage')"
            :width="colW.space"
          >
            <template slot-scope="scope">
              <div class="cell-space">
                <button
                  type="button"
                  class="tg"
                  :class="{ on: scope.row.spaceAvailable === 1 }"
                  @click="toggleSpace(scope.row)"
                >
                  <span class="tg-dot"></span>
                </button>
                <span
                  class="space-name"
                  :class="{ on: scope.row.spaceAvailable === 1 }"
                  :title="
                    scope.row.spaceAvailable === 1
                      ? scope.row.spaceDisplayName || scope.row.modelName
                      : $t('modelConfig.platformOnly')
                  "
                >
                  {{
                    scope.row.spaceAvailable === 1
                      ? scope.row.spaceDisplayName || scope.row.modelName
                      : $t("modelConfig.platformOnly")
                  }}
                </span>
              </div>
            </template>
          </el-table-column>

          <el-table-column
            v-if="activeTab === 'tts'"
            :label="$t('modelConfig.voiceManagement')"
            width="96"
            align="center"
          >
            <template slot-scope="scope">
              <button
                type="button"
                class="btn-voice"
                @click="openTtsDialog(scope.row)"
              >
                {{ $t("modelConfig.voiceManagement") }}
              </button>
            </template>
          </el-table-column>

          <el-table-column
            :label="$t('modelConfig.action')"
            :width="colW.action"
            align="right"
          >
            <template slot-scope="scope">
              <div class="cell-ops">
                <button
                  v-if="activeTab !== 'slm'"
                  type="button"
                  class="op-test"
                  @click="openTest(scope.row)"
                >
                  {{ $t("modelConfig.test.test") }}
                </button>
                <el-tooltip
                  :content="$t('modelConfig.edit')"
                  placement="top"
                  effect="dark"
                >
                  <button
                    type="button"
                    class="op-ico"
                    @click="editModel(scope.row)"
                  >
                    <i class="el-icon-edit-outline"></i>
                  </button>
                </el-tooltip>
                <el-tooltip
                  :content="$t('modelConfig.duplicate')"
                  placement="top"
                  effect="dark"
                >
                  <button
                    type="button"
                    class="op-ico"
                    @click="duplicateModel(scope.row)"
                  >
                    <i class="el-icon-document-copy"></i>
                  </button>
                </el-tooltip>
                <el-tooltip
                  :content="$t('modelConfig.delete')"
                  placement="top"
                  effect="dark"
                >
                  <button
                    type="button"
                    class="op-ico op-danger"
                    @click="deleteModel(scope.row)"
                  >
                    <i class="el-icon-delete"></i>
                  </button>
                </el-tooltip>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="tfoot">
          <div class="selbar">
            <span
              class="sel-count"
              :class="{ 'is-empty': !selectedModels.length }"
            >
              {{
                $t("modelConfig.selectedCount", {
                  count: selectedModels.length,
                })
              }}
            </span>
            <button
              v-if="selectedModels.length"
              type="button"
              class="link"
              @click="clearSelection"
            >
              {{ $t("modelConfig.clearSelection") }}
            </button>
            <span v-if="selectedModels.length" class="vline"></span>
            <button
              v-if="selectedModels.length"
              type="button"
              class="link link-danger"
              @click="batchDelete"
            >
              {{ $t("modelConfig.delete") }}
            </button>
          </div>
          <CustomPagination
            :total="total"
            :current-page="currentPage"
            :page-size="pageSize"
            :page-size-options="pageSizeOptions"
            @size-change="handlePageSizeChange"
            @page-change="handlePageChange"
          />
        </div>
      </div>
    </div>

    <ModelEditDialog
      :modelType="activeTab"
      :visible.sync="editDialogVisible"
      :modelData="editModelData"
      @save="handleModelSave"
    />
    <TtsModel
      :visible.sync="ttsDialogVisible"
      :ttsModelId="selectedTtsModelId"
      :modelConfig="selectedModelConfig"
    />
    <AddModelDialog
      :modelType="activeTab"
      :visible.sync="addDialogVisible"
      @confirm="handleAddConfirm"
    />
    <ModelTestDialog
      :visible.sync="testDialogVisible"
      :modelId="testModel.id"
      :modelName="testModel.modelName"
      :modelType="activeTab"
      @success="onTestSuccess"
      @finished="onTestSuccess"
    />
  </div>
</template>

<script>
import Api from "@/apis/api";
import AddModelDialog from "@/components/AddModelDialog.vue";
import HeaderBar from "@/components/HeaderBar.vue";
import ModelEditDialog from "@/components/ModelEditDialog.vue";
import ModelTestDialog from "@/components/ModelTestDialog.vue";
import TtsModel from "@/components/TtsModel.vue";
import CustomPagination from "@/components/CustomPagination.vue";

// 低于该宽度隐藏「供应商」列，把宽度让给模型名称与空间可用
const PROVIDER_BREAKPOINT = 1200;

export default {
  components: {
    HeaderBar,
    ModelEditDialog,
    ModelTestDialog,
    TtsModel,
    AddModelDialog,
    CustomPagination,
  },
  data() {
    return {
      // 模型类型：key 同时用于 i18n 与后端 modelType
      tabs: [
        { key: "vad", abbr: "VAD" },
        { key: "asr", abbr: "ASR" },
        { key: "llm", abbr: "LLM" },
        { key: "vllm", abbr: "VLLM" },
        { key: "intent", abbr: "INTENT" },
        { key: "tts", abbr: "TTS" },
        { key: "memory", abbr: "MEMORY" },
        { key: "rag", abbr: "RAG" },
      ],
      addDialogVisible: false,
      activeTab: "llm",
      search: "",
      editDialogVisible: false,
      editModelData: {},
      ttsDialogVisible: false,
      selectedTtsModelId: "",
      modelList: [],
      pageSizeOptions: [10, 20, 50, 100],
      currentPage: 1,
      pageSize: 10,
      total: 0,
      selectedModels: [],
      loading: false,
      selectedModelConfig: {},
      testDialogVisible: false,
      testModel: {},
      viewportWidth: typeof window !== "undefined" ? window.innerWidth : 1440,
      tableW: 0,
      tableObserver: null,
      sbW: 12,
    };
  },

  created() {
    this.loadData();
  },

  mounted() {
    this.$nextTick(this.observeTable);
    window.addEventListener("resize", this.handleViewportResize);
  },

  beforeDestroy() {
    window.removeEventListener("resize", this.handleViewportResize);
    if (this.tableObserver) {
      this.tableObserver.disconnect();
      this.tableObserver = null;
    }
  },

  computed: {
    // 「空间可用」只对这几类模型有意义
    supportsSpaceAvailability() {
      return ["llm", "vllm", "tts", "memory"].includes(this.activeTab);
    },
    // 窄屏隐藏「供应商」列
    showProvider() {
      return this.viewportWidth >= PROVIDER_BREAKPOINT;
    },
    // 列宽：按实测表格容器宽度显式计算（规范见 docs/design/table-spec.md）
    // 固定列给死值，剩余空间按 2.0 : 1.25 : 1.55 分摊到 名称 / 接口类型 / 空间可用，
    // 并始终预留 12px 作为竖向滚动条槽位，避免滚动条压住「操作」列按钮
    colW() {
      const w = this.tableW || this.viewportWidth - 280;
      // 预留竖向滚动条槽位（宽度实测，Windows 上通常是 15~17px）
      const c = Math.max(0, w - this.sbW);

      let tier;
      if (c >= 1500) {
        tier = { sel: 44, id: 172, status: 128, enabled: 78, isDefault: 76, action: 156, voice: 88 };
      } else if (c >= 1180) {
        tier = { sel: 44, id: 152, status: 120, enabled: 78, isDefault: 76, action: 148, voice: 84 };
      } else {
        tier = { sel: 40, id: 140, status: 112, enabled: 78, isDefault: 76, action: 140, voice: 44 };
      }

      const voice = this.activeTab === "tts" ? tier.voice : 0;
      const fixed =
        tier.sel + tier.id + tier.status + tier.enabled + tier.isDefault + tier.action + voice;
      const rest = Math.max(0, c - fixed);

      const WN = 2.0;
      const WP = 1.25;
      const WS = 1.55;
      const total = WN + WP + WS;

      // 文本列保底宽度：容器不够时不再压缩，改为出现横向滚动（S 档行为）
      const MIN_NAME = 150;
      const MIN_PROVIDER = 90;
      const MIN_SPACE = 140;
      const minSum = MIN_NAME + MIN_PROVIDER + MIN_SPACE;

      let name = MIN_NAME;
      let provider = MIN_PROVIDER;
      let space = MIN_SPACE;

      if (rest > minSum) {
        const extra = rest - minSum;
        const addName = Math.floor((extra * WN) / total);
        const addProvider = Math.floor((extra * WP) / total);
        name += addName;
        provider += addProvider;
        space += extra - addName - addProvider;
      }

      // 对应列不显示时，把它的宽度并回「模型名称」，保证表格始终铺满
      if (!this.showProvider) {
        name += provider;
        provider = 0;
      }
      if (!this.supportsSpaceAvailability) {
        name += space;
        space = 0;
      }

      return {
        sel: tier.sel,
        id: tier.id,
        name,
        status: tier.status,
        provider,
        enabled: tier.enabled,
        isDefault: tier.isDefault,
        space,
        action: tier.action,
      };
    },
  },

  watch: {
    testDialogVisible(val) {
      if (!val) this.loadData();
    },
    // 条件列增删、列宽档位变化后需要让 el-table 重新计算列宽
    showProvider() {
      this.relayoutTable();
    },
    colW() {
      this.relayoutTable();
    },
    activeTab() {
      this.relayoutTable();
    },
  },

  methods: {
    handleViewportResize() {
      this.viewportWidth = window.innerWidth;
    },
    // 监听表格容器实际宽度：列宽按它显式计算，窗口/侧栏变化时自动重算
    // 实测系统滚动条宽度：预留不足会让表格被挤出一根多余的横向滚动条
    measureScrollbarWidth() {
      const outer = document.createElement("div");
      outer.style.cssText =
        "position:absolute;top:-9999px;width:100px;height:100px;overflow:scroll";
      document.body.appendChild(outer);
      const w = outer.offsetWidth - outer.clientWidth;
      document.body.removeChild(outer);
      this.sbW = w > 0 ? w + 1 : 12;
    },
    observeTable() {
      this.measureScrollbarWidth();
      // 必须监听「页面容器」而不是表格卡片本身：
      // 卡片的宽度会被表格内容反向撑开，监听它会形成"列宽变大→表格变宽→卡片变宽→列宽再变大"的死循环
      const el = this.$el && this.$el.querySelector(".page");
      if (!el || typeof ResizeObserver === "undefined") return;
      const apply = (pageW) => {
        // 减去卡片左右各 1px 边框
        const w = Math.round(pageW) - 2;
        if (w > 0 && Math.abs(w - this.tableW) > 2) {
          this.tableW = w;
          this.relayoutTable();
        }
      };
      this.tableObserver = new ResizeObserver((entries) => {
        apply(entries[0].contentRect.width);
      });
      this.tableObserver.observe(el);
      apply(el.clientWidth);
    },

    relayoutTable() {
      this.$nextTick(() => {
        if (this.$refs.modelTable) {
          this.$refs.modelTable.doLayout();
        }
      });
    },
    // 连通状态副行：显示最近一次测试时间，无则不显示
    testTimeText(row) {
      if (!row || !row.lastTestTime || row.lastTestStatus === "running") {
        return "";
      }
      const d = new Date(row.lastTestTime);
      if (Number.isNaN(d.getTime())) return "";
      const pad = (n) => (n < 10 ? "0" + n : "" + n);
      return (
        pad(d.getMonth() + 1) +
        "-" +
        pad(d.getDate()) +
        " " +
        pad(d.getHours()) +
        ":" +
        pad(d.getMinutes())
      );
    },
    handlePageSizeChange(val) {
      this.pageSize = val;
      this.currentPage = 1;
      this.loadData();
    },
    openTtsDialog(row) {
      this.selectedTtsModelId = row.id;
      this.selectedModelConfig = row;
      this.ttsDialogVisible = true;
    },
    openTest(row) {
      this.testModel = row;
      row.lastTestStatus = "running";
      this.testDialogVisible = true;
    },
    onTestSuccess() {
      this.loadData();
    },
    handleMenuSelect(key) {
      if (this.activeTab === key) return;
      this.activeTab = key;
      this.currentPage = 1;
      this.pageSize = 10;
      this.search = "";
      this.selectedModels = [];
      this.loadData();
    },
    handleSearch() {
      this.currentPage = 1;
      this.loadData();
    },
    clearSearch() {
      this.search = "";
      this.currentPage = 1;
      this.loadData();
    },
    clearSelection() {
      if (this.$refs.modelTable) {
        this.$refs.modelTable.clearSelection();
      }
    },
    // 批量删除
    batchDelete() {
      if (this.selectedModels.length === 0) {
        this.$message.warning(this.$t("modelConfig.selectModelsFirst"));
        return;
      }

      this.$confirm(
        this.$t("modelConfig.confirmBatchDelete"),
        this.$t("message.info"),
        {
          confirmButtonText: this.$t("common.confirm"),
          cancelButtonText: this.$t("common.cancel"),
          type: "warning",
        }
      )
        .then(() => {
          const deletePromises = this.selectedModels.map(
            (model) =>
              new Promise((resolve) => {
                Api.model.deleteModel(model.id, ({ data }) =>
                  resolve(data.code === 0)
                );
              })
          );

          Promise.all(deletePromises).then((results) => {
            if (results.every(Boolean)) {
              this.$message.success({
                message: this.$t("modelConfig.batchDeleteSuccess"),
                showClose: true,
              });
              this.loadData();
            } else {
              this.$message.error({
                message: this.$t("modelConfig.partialDeleteFailed"),
                showClose: true,
              });
            }
          });
        })
        .catch(() => {
          this.$message.info(this.$t("modelConfig.deleteCancelled"));
        });
    },
    addModel() {
      this.addDialogVisible = true;
    },
    editModel(model) {
      this.editModelData = JSON.parse(JSON.stringify(model));
      this.editDialogVisible = true;
    },
    duplicateModel(model) {
      this.editModelData = JSON.parse(JSON.stringify(model));
      this.editModelData.duplicateMode = true;
      this.editDialogVisible = true;
    },
    // 删除单个模型
    deleteModel(model) {
      this.$confirm(
        this.$t("modelConfig.confirmDelete"),
        this.$t("message.info"),
        {
          confirmButtonText: this.$t("common.confirm"),
          cancelButtonText: this.$t("common.cancel"),
          type: "warning",
        }
      )
        .then(() => {
          Api.model.deleteModel(model.id, ({ data }) => {
            if (data.code === 0) {
              this.$message.success({
                message: this.$t("modelConfig.deleteSuccess"),
                showClose: true,
              });
              this.loadData();
            } else {
              this.$message.error({
                message: data.msg || this.$t("modelConfig.deleteFailed"),
                showClose: true,
              });
            }
          });
        })
        .catch(() => {
          this.$message.info(this.$t("modelConfig.deleteCancelled"));
        });
    },
    handlePageChange(page) {
      this.currentPage = page;
      this.loadData();
    },
    handleModelSave({ provideCode, formData, done }) {
      const modelType = this.activeTab;
      const id = formData.id;

      if (this.editModelData.duplicateMode) {
        formData.id = "";
        Api.model.addModel({ modelType, provideCode, formData }, ({ data }) => {
          if (data.code === 0) {
            this.$message.success(this.$t("modelConfig.duplicateSuccess"));
            this.loadData();
            this.editDialogVisible = false;
          } else {
            this.$message.error(
              data.msg || this.$t("modelConfig.duplicateFailed")
            );
          }
          done && done();
        });
      } else {
        Api.model.updateModel(
          { modelType, provideCode, id, formData },
          ({ data }) => {
            if (data.code === 0) {
              this.$message.success(this.$t("modelConfig.saveSuccess"));
              this.loadData();
              this.editDialogVisible = false;
            } else {
              this.$message.error(data.msg || this.$t("modelConfig.saveFailed"));
            }
            done && done();
          }
        );
      }
    },
    handleSelectionChange(val) {
      this.selectedModels = val;
    },

    // 新增模型配置
    handleAddConfirm(newModel) {
      const params = {
        modelType: this.activeTab,
        provideCode: newModel.provideCode,
        formData: {
          ...newModel,
          isDefault: newModel.isDefault ? 1 : 0,
          isEnabled: newModel.isEnabled ? 1 : 0,
          configJson: newModel.configJson,
        },
      };

      Api.model.addModel(params, ({ data }) => {
        if (data.code === 0) {
          this.$message.success({
            message: this.$t("modelConfig.addSuccess"),
            showClose: true,
          });
          this.loadData();
        } else {
          this.$message.error({
            message: data.msg || this.$t("modelConfig.addFailed"),
            showClose: true,
          });
        }
      });
    },

    // 获取模型配置列表
    loadData() {
      this.loading = true;
      const params = {
        modelType: this.activeTab,
        modelName: this.search,
        page: this.currentPage,
        limit: this.pageSize,
      };

      Api.model.getModelList(params, ({ data }) => {
        this.loading = false;
        if (data.code === 0) {
          this.modelList = data.data.list;
          this.total = data.data.total;
        } else {
          this.$message.error(
            data.msg || this.$t("modelConfig.fetchModelsFailed")
          );
        }
      });
    },
    // 启用 / 禁用（自绘开关，点击后先乐观更新，失败再回滚）
    toggleEnabled(model) {
      // 默认模型且已启用时不允许关闭
      if (model.isDefault === 1 && model.isEnabled === 1) return;
      const next = model.isEnabled === 1 ? 0 : 1;
      const prev = model.isEnabled;
      model.isEnabled = next;

      Api.model.updateModelStatus(model.id, next, ({ data }) => {
        if (data.code === 0) {
          this.$message.success(
            next === 1
              ? this.$t("modelConfig.enableSuccess")
              : this.$t("modelConfig.disableSuccess")
          );
          this.loadData();
        } else {
          model.isEnabled = prev;
          this.$message.error(
            data.msg || this.$t("modelConfig.operationFailed")
          );
        }
      });
    },
    // 设为默认模型（已是默认则不再重复设置）
    toggleDefault(model) {
      if (model.isDefault === 1) return;
      Api.model.setDefaultModel(model.id, ({ data }) => {
        if (data.code === 0) {
          this.$message.success(this.$t("modelConfig.setDefaultSuccess"));
          this.loadData();
        } else {
          this.$message.error(
            data.msg || this.$t("modelConfig.operationFailed")
          );
        }
      });
    },
    // 开放 / 关闭「空间可用」
    toggleSpace(model) {
      const next = model.spaceAvailable === 1 ? 0 : 1;
      const prev = model.spaceAvailable;
      model.spaceAvailable = next;

      Api.model.updateSpaceAvailability(model.id, next, ({ data }) => {
        if (data.code === 0) {
          this.$message.success(this.$t("modelConfig.spaceAvailabilitySuccess"));
          this.loadData();
        } else {
          model.spaceAvailable = prev;
          this.$message.error(
            data.msg || this.$t("modelConfig.spaceAvailabilityFailed")
          );
        }
      });
    },
  },
};
</script>

<style lang="scss" scoped>
.welcome {
  --ink: #1b2233;
  --ink-2: #3c4657;
  --ink-3: #5c667a;
  --muted: #7c8698;
  --faint: #98a1b2;
  --brand: #2f6bff;
  --brand-ink: #2450c8;
  --brand-soft: #eef3fe;
  --ok: #2f9e7d;
  --bad: #cf4b4b;
  --idle: #a5adbb;
  --canvas: #f6f8fb;
  --surface: #ffffff;
  --line: #e9edf4;
  --line-soft: #f1f4f9;
  --ease: cubic-bezier(0.16, 1, 0.3, 1);

  display: flex;
  flex-direction: column;
  background: transparent;
  color: var(--ink-2);
}

.page {
  /* 铺满整个内容区：列宽由 colW 按实测容器宽度显式计算，不再用 max-width 收窄 */
  width: 100%;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  /* 高度随内容：整页滚动，表格不再自带竖向滚动条 */
  padding-bottom: 8px;
}

/* ---------------- 标题 ---------------- */
.page-head {
  flex: none;
  padding: 30px 0 22px;
}

.page-title {
  margin: 0;
  font-size: 25px;
  line-height: 32px;
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--ink);
}

/* ---------------- 类型切换 ---------------- */
.type-tabs {
  flex: none;
  display: flex;
  align-items: stretch;
  height: 44px;
  border-bottom: 1px solid var(--line);
  overflow-x: auto;
  overflow-y: hidden;
  scrollbar-width: none;
  -ms-overflow-style: none;
  -webkit-mask-image: linear-gradient(
    to right,
    #000 calc(100% - 28px),
    transparent
  );
  mask-image: linear-gradient(to right, #000 calc(100% - 28px), transparent);

  &::-webkit-scrollbar {
    display: none;
  }
}

.tab {
  flex: none;
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  padding: 0 14px;
  border: 0;
  background: none;
  cursor: pointer;
  position: relative;
  font-family: inherit;
  color: var(--muted);
  transition: color 0.18s var(--ease);

  &:first-child {
    padding-left: 0;
  }

  &::after {
    content: "";
    position: absolute;
    left: 0;
    right: 0;
    bottom: -1px;
    height: 2px;
    border-radius: 2px 2px 0 0;
    background: transparent;
    transition: background 0.18s var(--ease);
  }

  &:hover {
    color: var(--ink);
  }

  &.active {
    color: var(--ink);

    .tab-txt {
      font-weight: 650;
    }

    .tab-abbr {
      color: var(--brand);
    }

    &::after {
      background: var(--brand);
    }
  }
}

.tab-txt {
  font-size: 13.5px;
  font-weight: 500;
  white-space: nowrap;
}

.tab-abbr {
  font-size: 10px;
  font-weight: 650;
  letter-spacing: 0.08em;
  color: #b3bac7;
  white-space: nowrap;
  transition: color 0.18s var(--ease);
}

/* ---------------- 工具栏 ---------------- */
.toolbar {
  flex: none;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 0 14px;
}

.search {
  position: relative;
  display: flex;
  align-items: center;
  height: 34px;
  width: 300px;
  padding: 0 4px 0 11px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 9px;
  transition: border-color 0.18s var(--ease), box-shadow 0.18s var(--ease);

  &:focus-within {
    border-color: #c3d3f7;
    box-shadow: 0 0 0 3px rgba(47, 107, 255, 0.08);
  }
}

.search-ico {
  font-size: 14px;
  color: #a9b2c1;
  flex: none;
}

.search-input {
  flex: 1;
  min-width: 0;
  height: 100%;
  padding: 0 6px;
  border: 0;
  outline: 0;
  background: transparent;
  font-family: inherit;
  font-size: 12.5px;
  color: var(--ink);

  &::placeholder {
    color: #a8b0bf;
  }
}

.search-clear {
  flex: none;
  width: 20px;
  height: 20px;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: #a8b0bf;
  cursor: pointer;
  font-size: 12px;

  &:hover {
    background: var(--line-soft);
    color: var(--ink-3);
  }
}

.search-btn {
  flex: none;
  height: 26px;
  padding: 0 11px;
  border: 0;
  border-radius: 6px;
  background: var(--brand-soft);
  color: var(--brand-ink);
  font-family: inherit;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.18s var(--ease);

  &:hover {
    background: #e2ebfe;
  }
}

.btn-primary {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 15px;
  border: 0;
  border-radius: 9px;
  background: var(--brand);
  color: #fff;
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  box-shadow: 0 1px 2px rgba(47, 107, 255, 0.24);
  transition: background 0.18s var(--ease), transform 0.18s var(--ease);

  i {
    font-size: 13px;
  }

  &:hover {
    background: #2459e0;
  }

  &:active {
    transform: translateY(1px);
  }
}

/* ---------------- 表格容器 ---------------- */
.surface {
  /* 卡片高度跟随内容，整页滚动 */
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 12px;
  overflow: hidden;
}

/* ---------------- 表格 ---------------- */
.model-table {
  min-width: 0;

  &::before {
    display: none;
  }

  ::v-deep th.el-table__cell {
    height: 40px;
    padding: 0;
    background: #fbfcfe;
    border-bottom: 1px solid var(--line);
    font-weight: 600;
    font-size: 12px;
    color: var(--ink-3);
    letter-spacing: 0.01em;

    .cell {
      white-space: nowrap;
    }
  }

  ::v-deep td.el-table__cell {
    height: 53px;
    padding: 0;
    border-bottom: 1px solid var(--line-soft);
  }

  ::v-deep .el-table__row:last-child td.el-table__cell {
    border-bottom: 0;
  }

  ::v-deep .el-table__body tr:hover > td.el-table__cell {
    background: #f8fafd;
  }

  ::v-deep .cell {
    padding: 0 10px;
    font-size: 12.5px;
    color: var(--ink-2);
    line-height: 1.4;
  }

  /* 操作列内容较密，收窄内边距避免按钮被裁 */
  ::v-deep td.el-table__cell:last-child .cell,
  ::v-deep th.el-table__cell:last-child .cell {
    padding: 0 6px;
  }

  ::v-deep .el-checkbox__inner {
    border-color: #cfd6e2;
    border-radius: 3px;
  }

  ::v-deep .el-checkbox__input.is-checked .el-checkbox__inner,
  ::v-deep .el-checkbox__input.is-indeterminate .el-checkbox__inner {
    background-color: var(--brand);
    border-color: var(--brand);
  }

  /* 开关：完全自绘，不依赖 el-switch，避免与项目全局
     .el-switch__core（35px 轨道 + padding 0 20px）冲突导致旋钮错位 */
  ::v-deep .tg {
    position: relative;
    flex: none;
    width: 38px;
    height: 20px;
    padding: 0;
    border: 0;
    border-radius: 10px;
    background: #e3e7ee;
    /* 浅色轨道在白色卡片上容易糊掉，加一圈极淡内描边保证边界可辨 */
    box-shadow: inset 0 0 0 1px rgba(23, 34, 58, 0.06);
    cursor: pointer;
    transition: background 0.2s var(--ease);

    .tg-dot {
      position: absolute;
      top: 2px;
      left: 2px;
      width: 16px;
      height: 16px;
      border-radius: 50%;
      background: #fff;
      box-shadow: 0 1px 3px rgba(23, 34, 58, 0.22);
      transition: transform 0.2s var(--ease);
    }

    &.on {
      background: var(--brand);

      .tg-dot {
        transform: translateX(18px);
      }
    }

    &.lock {
      background: #cfdbf8;
      cursor: not-allowed;
    }

    &:hover:not(.lock) {
      filter: brightness(0.96);
    }
  }

  .sw-wrap {
    display: inline-flex;
    align-items: center;
    gap: 3px;
  }

  .sw-lock {
    font-size: 11px;
    color: #a3abba;
  }

}

/* 单元格内容 */
.cell-id {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-family: ui-monospace, "SFMono-Regular", "Cascadia Mono", Consolas,
    "Liberation Mono", monospace;
  font-size: 12px;
  color: var(--ink-3);
  letter-spacing: 0.01em;
}

.cell-name {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

.name-txt {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.badge-default {
  flex: none;
  padding: 0 5px;
  height: 17px;
  line-height: 17px;
  border-radius: 4px;
  background: var(--brand-soft);
  color: var(--brand-ink);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.cell-status {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

.dot {
  flex: none;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--idle);
  box-shadow: 0 0 0 3px rgba(165, 173, 187, 0.14);

  &.pass {
    background: var(--ok);
    box-shadow: 0 0 0 3px rgba(47, 158, 125, 0.14);
  }

  &.fail {
    background: var(--bad);
    box-shadow: 0 0 0 3px rgba(207, 75, 75, 0.14);
  }

  &.running {
    background: var(--brand);
    box-shadow: 0 0 0 3px rgba(47, 107, 255, 0.14);
    animation: dot-pulse 1.1s var(--ease) infinite;
  }
}

@keyframes dot-pulse {
  50% {
    opacity: 0.32;
  }
}

.status-copy {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.status-main {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink-3);
  line-height: 1.3;
  white-space: nowrap;

  &.pass {
    color: #23806a;
  }

  &.fail {
    color: #b84646;
  }

  &.running {
    color: var(--brand-ink);
  }
}

.status-sub {
  font-size: 10.5px;
  color: var(--faint);
  line-height: 1.3;
  white-space: nowrap;
}

.cell-provider {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--ink-3);
}

.cell-space {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

.space-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11.5px;
  color: #a3abba;

  &.on {
    color: #23806a;
    font-weight: 550;
  }
}

.switch-lock {
  display: inline-flex;
  align-items: center;
  gap: 3px;
}

.lock-ico {
  font-size: 11px;
  color: #a3abba;
}

.btn-voice {
  height: 26px;
  padding: 0 10px;
  border: 1px solid var(--line);
  border-radius: 7px;
  background: #fff;
  color: var(--ink-3);
  font-family: inherit;
  font-size: 11.5px;
  font-weight: 550;
  cursor: pointer;
  white-space: nowrap;
  transition: border-color 0.18s var(--ease), color 0.18s var(--ease),
    background 0.18s var(--ease);

  &:hover {
    border-color: #c9d6ec;
    background: #f7f9fe;
    color: var(--brand-ink);
  }
}

.cell-ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 2px;
}

.op-test {
  height: 26px;
  padding: 0 7px;
  margin-right: 2px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--brand-ink);
  font-family: inherit;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.18s var(--ease);

  &:hover {
    background: var(--brand-soft);
  }
}

.op-ico {
  width: 24px;
  height: 26px;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #9aa3b3;
  cursor: pointer;
  font-size: 13px;
  transition: background 0.18s var(--ease), color 0.18s var(--ease);

  &:hover {
    background: var(--line-soft);
    color: var(--ink);
  }

  &.op-danger:hover {
    background: #fbeced;
    color: var(--bad);
  }
}

/* ---------------- 底部 ---------------- */
.tfoot {
  flex: none;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-height: 58px;
  padding: 0 16px;
  border-top: 1px solid var(--line);
  background: var(--surface);
}

.selbar {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.sel-count {
  font-size: 12px;
  color: var(--ink-3);
  white-space: nowrap;

  &.is-empty {
    color: var(--faint);
  }
}

.vline {
  width: 1px;
  height: 12px;
  background: var(--line);
}

.link {
  padding: 3px 7px;
  border: 0;
  border-radius: 5px;
  background: transparent;
  font-family: inherit;
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-3);
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.18s var(--ease), color 0.18s var(--ease);

  &:hover {
    background: var(--line-soft);
    color: var(--ink);
  }

  &.link-danger {
    color: #b95050;

    &:hover {
      background: #fbeced;
      color: var(--bad);
    }
  }
}

/* ============================================================
   响应式：与 AppShell 断点对齐
   ≥1440 舒适态 · 1200–1439 紧凑态 · <1200 隐藏供应商 · <1024 表格横滚
   横向留白由外壳 .app-viewport 提供，这里只调节奏与密度
   ============================================================ */
@media (max-width: 1023px) {
  .page-head {
    padding: 18px 0 14px;
  }

  .toolbar {
    flex-wrap: wrap;
    row-gap: 10px;
    padding: 14px 0 12px;
  }

  .search {
    flex: 1 1 100%;
    width: auto;
  }

  .btn-primary {
    margin-left: auto;
  }

  .tfoot {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
    padding: 10px 12px;
    min-height: 0;
  }

  .selbar {
    justify-content: flex-start;
  }
}

@media (max-width: 760px) {
  .page-title {
    font-size: 22px;
  }

  .tab {
    padding: 0 11px;
  }
}

@media (max-height: 820px) {
  .page-head {
    padding: 18px 0 14px;
  }

  .toolbar {
    padding: 12px 0 10px;
  }
}
</style>

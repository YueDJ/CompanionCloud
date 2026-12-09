<template>
  <div class="kb-page">
    <!-- 页头（AppShell 原生，无 HeaderBar） -->
    <header class="page-header">
      <div class="header-copy">
        <p class="page-kicker">空间资源 · Knowledge</p>
        <h1>{{ $t('knowledgeBaseManagement.title') }}</h1>
        <p class="page-sub">
          空间内共享的知识库
          <span class="dot-sep"></span>
          管理员可新建、上传与检索测试，成员仅可查看
        </p>
      </div>
      <div class="header-actions">
        <span v-if="isMemberOnly" class="readonly-chip">
          <i class="el-icon-lock"></i>
          成员只读
        </span>
        <el-button v-else type="primary" class="primary-action" icon="el-icon-plus" @click="showAddDialog">
          {{ $t('knowledgeBaseManagement.addKnowledgeBase') }}
        </el-button>
      </div>
    </header>

    <!-- 统计条 -->
    <section class="kb-stats" aria-label="知识库概览">
      <div class="kb-stat">
        <div class="stat-copy">
          <span class="stat-label">知识库</span>
          <b class="stat-value">{{ numberText(knowledgeBases.length) }}<small>个</small></b>
          <em class="stat-note">{{ numberText(enabledCount) }} 个已启用 · {{ numberText(knowledgeBases.length - enabledCount) }} 个停用</em>
        </div>
        <span class="stat-icon"><i class="el-icon-notebook-2"></i></span>
      </div>
      <div class="kb-stat">
        <div class="stat-copy">
          <span class="stat-label">文档总数</span>
          <b class="stat-value">{{ numberText(totalDocumentCount) }}<small>篇</small></b>
          <em class="stat-note">来自 {{ numberText(knowledgeBases.length) }} 个知识库的已收录文档</em>
        </div>
        <span class="stat-icon mint"><i class="el-icon-document"></i></span>
      </div>
      <div class="kb-stat">
        <div class="stat-copy">
          <span class="stat-label">已挂载人格</span>
          <b class="stat-value">{{ numberText(totalAgentCount) }}<small>次挂载</small></b>
          <em class="stat-note warm">{{ numberText(mountedKnowledgeBaseCount) }} 个知识库已被人格引用</em>
        </div>
        <span class="stat-icon warm"><i class="el-icon-user-solid"></i></span>
      </div>
    </section>

    <!-- 工具栏 -->
    <div class="kb-toolbar">
      <el-input
        v-model="searchKbName"
        class="kb-search"
        prefix-icon="el-icon-search"
        clearable
        :placeholder="$t('knowledgeBaseManagement.searchPlaceholder')"
        @keyup.enter.native="handleSearchKb"
        @clear="handleSearchKb"
      />
      <el-button class="soft-button" @click="handleSearchKb">{{ $t('knowledgeBaseManagement.search') }}</el-button>
      <div class="kb-filter" role="tablist" aria-label="状态筛选">
        <button
          v-for="tab in statusTabs"
          :key="tab.value"
          type="button"
          class="filter-tab"
          :class="{ active: statusFilter === tab.value }"
          @click="statusFilter = tab.value"
        >
          {{ tab.label }}<i>{{ tab.count }}</i>
        </button>
      </div>
      <span class="list-hint">共 {{ numberText(visibleKnowledgeBases.length) }} 个知识库 · 空间内共享，成员只读可见</span>
    </div>

    <!-- 卡片网格 -->
    <div class="kb-body" v-loading="loading" :element-loading-text="$t('knowledgeBaseManagement.loading')">
      <div v-if="visibleKnowledgeBases.length" class="kb-grid">
        <article
          v-for="(kb, index) in visibleKnowledgeBases"
          :key="kb.datasetId || kb.id"
          class="kb-card"
          :class="{
            active: selectedKb && selectedKb.datasetId === kb.datasetId,
            off: Number(kb.status) !== 1
          }"
          @click="selectKnowledgeBase(kb)"
        >
          <div class="card-top">
            <span class="kb-icon" :class="getCardColorClass(index)">
              <ManualIcon :color="getIconColor(index)" />
            </span>
            <div class="kb-title">
              <h3 :title="kb.name">{{ kb.name }}</h3>
              <span>{{ updatedLabel(kb) }}</span>
            </div>
            <div class="kb-state">
              <el-switch
                v-if="!isMemberOnly"
                :value="kb.status"
                :active-value="1"
                :inactive-value="0"
                active-color="#2f6bff"
                inactive-color="#cfd8e6"
                @click.native.stop
                @change="value => handleStatusChange(kb, value)"
              />
              <span class="pill" :class="Number(kb.status) === 1 ? 'pill-on' : 'pill-off'">
                <i></i>
                {{ getStatusText(kb) }}
              </span>
            </div>
          </div>

          <p class="kb-desc">{{ kb.description || '暂无描述' }}</p>

          <div v-if="kb.errorMessage" class="kb-warning">
            <i class="el-icon-warning-outline"></i>
            <span :title="kb.errorMessage">{{ kb.errorMessage }}</span>
          </div>

          <div class="kb-meta">
            <div><span>文档</span><b>{{ numberText(kb.documentCount) }}</b></div>
            <i class="vr"></i>
            <div><span>切片</span><b>{{ numberText(kb.chunkCount) }}</b></div>
            <i class="vr"></i>
            <div>
              <span>挂载人格</span>
              <b :class="{ 'is-zero': !Number(kb.agentCount) }">{{ numberText(kb.agentCount) }}</b>
            </div>
          </div>

          <div class="kb-foot">
            <span class="model-tag">
              <i class="el-icon-cpu"></i>
              {{ ragModelName(kb) }}
            </span>
            <div class="kb-actions">
              <button type="button" class="link-button" @click.stop="openDetail(kb)">详情</button>
              <button v-if="!isMemberOnly" type="button" class="soft-button xs" @click.stop="editKnowledgeBase(kb)">
                编辑
              </button>
              <button v-if="!isMemberOnly" type="button" class="danger-button xs" @click.stop="deleteKnowledgeBase(kb)">
                删除
              </button>
            </div>
          </div>
        </article>
      </div>

      <div v-else-if="!loading" class="kb-empty">
        <span class="empty-icon"><i class="el-icon-notebook-2"></i></span>
        <h2>{{ knowledgeBases.length ? '没有匹配的知识库' : '还没有创建知识库' }}</h2>
        <p>{{ knowledgeBases.length ? '试试调整搜索词或状态筛选。' : '创建一个知识库后即可上传文档，并在人格中挂载使用。' }}</p>
        <el-button v-if="!isMemberOnly && !knowledgeBases.length" type="primary" @click="showAddDialog">
          {{ $t('knowledgeBaseManagement.addKnowledgeBase') }}
        </el-button>
      </div>
    </div>

    <!-- 文档区（沿用 KnowledgeBaseItem：上传 / 解析 / 删除 / 切片 / 召回测试） -->
    <section v-if="selectedKb" ref="kbDetail" class="kb-detail">
      <KnowledgeBaseItem
        ref="knowledgeBaseItem"
        :kb="selectedKb"
        :readonly="isMemberOnly"
        @upload="showUploadDialog"
        @retrieval-test="showRetrievalTestDialog"
        @view-slices="handleViewSlices"
        @refresh="refreshDocuments"
      />
    </section>

    <!-- Knowledge Base Dialog -->
    <KnowledgeBaseDialog
      ref="knowledgeBaseDialog"
      :title="dialogTitle"
      :visible.sync="dialogVisible"
      :form="knowledgeBaseForm"
      @submit="handleSubmit"
      @cancel="dialogVisible = false"
    />

    <!-- Slice Dialog -->
    <CustomDialog
      :title="`${$t('knowledgeFileUpload.viewSlices')} - ${currentDocumentName}`"
      :visible.sync="sliceDialogVisible"
      width="1200px"
      size="large"
      :footer="false"
    >
      <div class="slice-management">
        <div v-loading="sliceLoading" class="slice-content-container">
          <div v-if="sliceList.length > 0" class="slice-cards-container">
            <div v-for="(slice, index) in sliceList" :key="index" class="slice-card">
              <div class="slice-card-content">
                <span class="clice-index">{{ $t('knowledgeFileUpload.slice') }} {{ (sliceCurrentPage - 1) * slicePageSize + index + 1 }}</span>
                <div class="content-text">{{ slice.content }}</div>
              </div>
            </div>
          </div>
          <div v-else class="no-slice-data">
            <el-empty :description="$t('knowledgeFileUpload.noSliceData')"></el-empty>
          </div>
        </div>
        <div class="slice-pagination">
          <CustomPagination
            :total="parseInt(sliceTotal)"
            :current-page="sliceCurrentPage"
            :page-size="slicePageSize"
            :page-size-options="[10, 20, 50]"
            @size-change="handleSliceSizeChange"
            @page-change="handleSlicePageChange"
          />
        </div>
      </div>
    </CustomDialog>

    <!-- Upload Dialog -->
    <CustomDialog
      :title="$t('knowledgeFileUpload.uploadDocument')"
      :visible.sync="uploadDialogVisible"
      width="800px"
      :close-on-click-modal="false"
      :confirmLoading="uploading"
      @close="handleUploadDialogClose"
      @confirm="handleBatchUploadSubmit"
    >
      <el-upload
        ref="uploadRef"
        action="#"
        :auto-upload="false"
        :show-file-list="false"
        :on-change="handleFileChange"
        multiple
        accept=".doc,.docx,.pdf,.txt,.md,.mdx,.csv,.xls,.xlsx,.ppt,.pptx"
        drag
      >
        <i class="el-icon-upload"></i>
        <div class="el-upload__text">{{ $t('knowledgeFileUpload.dragOrClick') }}</div>
        <div class="el-upload__tip" slot="tip">{{ $t('knowledgeFileUpload.uploadTip') }}</div>
      </el-upload>
      <!-- 已选择文件列表 -->
      <div class="selected-files-section" v-if="selectedFilesList.length > 0">
        <h4>{{ $t('knowledgeFileUpload.selectedFiles') }} ({{ selectedFilesList.length }})</h4>
        <div class="selected-files-list">
          <div v-for="(file, index) in selectedFilesList" :key="index" class="selected-file-item">
            <div class="file-info">
              <i class="el-icon-document"></i>
              <span class="file-name">{{ file.name }}</span>
              <span class="file-size">{{ formatFileSize(file.size) }}</span>
            </div>
            <el-button type="text" class="remove-btn" @click="removeSelectedFile(index)">
              <i class="el-icon-close"></i>
            </el-button>
          </div>
        </div>
      </div>
    </CustomDialog>

    <!-- Retrieval Test Dialog -->
    <CustomDialog
      :title="$t('knowledgeFileUpload.retrievalTest')"
      :visible.sync="retrievalTestDialogVisible"
      width="1200px"
      size="large"
      :close-on-click-modal="false"
      :confirm-text="$t('knowledgeFileUpload.executeTest')"
      :confirmLoading="retrievalTestLoading"
      @confirm="runRetrievalTest"
    >
      <div class="retrieval-test-form">
        <el-form :model="retrievalTestForm" label-width="100px" @submit.native.prevent>
          <el-form-item :label="$t('knowledgeFileUpload.testQuestion')" required>
            <el-input
              v-model="retrievalTestForm.question"
              @keyup.enter.native="runRetrievalTest"
              clearable
              :placeholder="$t('knowledgeFileUpload.testQuestionPlaceholder')"
            />
          </el-form-item>
        </el-form>
        <div v-if="retrievalTestResult" class="retrieval-test-result" style="margin-top: 20px;">
          <div class="result-chunks" v-if="retrievalTestResult.chunks.length">
            <div v-for="(chunk, index) in retrievalTestResult.chunks" :key="index" class="result-chunk">
              <div class="chunk-left">
                <div class="chunk-similarity">
                  <p class="similarity-label">{{ $t('knowledgeFileUpload.comprehensiveSimilarity') }}</p>
                  <p class="similarity-value">{{ (chunk.similarity || 0).toFixed(4) }}</p>
                  <el-progress
                    :percentage="Math.round((chunk.similarity || 0) * 100)"
                    :stroke-width="6"
                    :show-text="false"
                    class="similarity-progress"
                  />
                </div>
              </div>
              <el-divider direction="vertical"></el-divider>
              <div class="chunk-right">
                <div class="chunk-content">
                  <div class="chunk-right-header">
                    <span class="chunk-source">{{ $t('knowledgeFileUpload.sourceDocument') }}：{{ chunk.document_keyword || '-' }}</span>
                    <span class="chunk-index">{{ $t('knowledgeFileUpload.slice') }} {{ index + 1 }}</span>
                  </div>
                  <p>{{ chunk.content }}</p>
                </div>
              </div>
            </div>
          </div>
          <el-empty v-else :description="$t('knowledgeFileUpload.noSliceData')"></el-empty>
        </div>
      </div>
    </CustomDialog>
  </div>
</template>

<script>
import Api from "@/apis/api";
import KnowledgeBaseDialog from "@/components/KnowledgeBaseDialog.vue";
import KnowledgeBaseItem from "./KnowledgeBaseItem.vue";
import ManualIcon from "@/components/ManualIcon.vue";
import CustomDialog from "@/components/CustomDialog.vue";
import CustomPagination from "@/components/CustomPagination.vue";

export default {
  components: { KnowledgeBaseDialog, KnowledgeBaseItem, ManualIcon, CustomDialog, CustomPagination },
  data() {
    return {
      knowledgeBases: [],
      selectedKb: null,
      searchKbName: '',
      statusFilter: 'all',
      ragModelNames: {},
      loading: false,
      dialogVisible: false,
      dialogTitle: '',
      knowledgeBaseForm: {
        id: null,
        datasetId: null,
        name: '',
        description: '',
        status: 1
      },
      uploadDialogVisible: false,
      sliceDialogVisible: false,
      retrievalTestDialogVisible: false,
      retrievalTestForm: {
        question: ''
      },
      retrievalTestResult: null,
      retrievalTestLoading: false,
      selectedFilesList: [],
      uploading: false,
      currentDocumentId: '',
      currentDocumentName: '',
      sliceList: [],
      sliceLoading: false,
      sliceCurrentPage: 1,
      slicePageSize: 10,
      sliceTotal: 0,
    };
  },
  computed: {
    currentTenantRole() {
      // 优先使用持久化的空间作用域角色，其次会话内的 currentUserRole，最后用成员关系兜底
      const scope = this.$store.state.tenantScope || {};
      if (scope.role) {
        return scope.role;
      }
      const tenant = this.$store.state.tenant || {};
      if (tenant.currentUserRole) {
        return tenant.currentUserRole;
      }
      const memberships = (this.$store.state.authContext || {}).memberships || [];
      const matched = memberships.find(
        (item) => item && (
          String(item.tenantId) === String(scope.scopeId || '')
          || String(item.tenantId) === String(scope.tenantId || '')
        )
      );
      return matched ? matched.role : '';
    },
    isPlatformAdminUser() {
      const userInfo = this.$store.state.userInfo || {};
      const authContext = this.$store.state.authContext || {};
      const scope = this.$store.state.tenantScope || {};
      return Boolean(
        userInfo.platformAdmin
        || userInfo.superAdmin
        || authContext.platformAdmin
        || scope.scopeType === 'platform_scope'
      );
    },
    // 空间成员（member）为只读：隐藏所有写操作与召回测试；
    // 角色解析不到时保守按 member 只读处理，避免越权 UI（后端仍有 403 兜底）
    isMemberOnly() {
      if (this.isPlatformAdminUser) {
        return false;
      }
      const role = this.currentTenantRole;
      if (!role) {
        return true;
      }
      return role === 'member';
    },
    enabledCount() {
      return this.knowledgeBases.filter((kb) => Number(kb.status) === 1).length;
    },
    totalDocumentCount() {
      return this.knowledgeBases.reduce((sum, kb) => sum + (Number(kb.documentCount) || 0), 0);
    },
    // 后端按「知识库 → 去重后的人格集合」返回 agentCount，这里累加即为挂载关系总数
    totalAgentCount() {
      return this.knowledgeBases.reduce((sum, kb) => sum + (Number(kb.agentCount) || 0), 0);
    },
    mountedKnowledgeBaseCount() {
      return this.knowledgeBases.filter((kb) => Number(kb.agentCount) > 0).length;
    },
    statusTabs() {
      return [
        { value: 'all', label: '全部', count: this.knowledgeBases.length },
        { value: 'enabled', label: '已启用', count: this.enabledCount },
        { value: 'disabled', label: '停用', count: this.knowledgeBases.length - this.enabledCount }
      ];
    },
    visibleKnowledgeBases() {
      if (this.statusFilter === 'enabled') {
        return this.knowledgeBases.filter((kb) => Number(kb.status) === 1);
      }
      if (this.statusFilter === 'disabled') {
        return this.knowledgeBases.filter((kb) => Number(kb.status) !== 1);
      }
      return this.knowledgeBases;
    },
  },
  created() {
    this.fetchKnowledgeBases();
    this.loadRagModelNames();
  },
  methods: {
    fetchKnowledgeBases() {
      this.loading = true;
      Api.knowledgeBase.getKnowledgeBaseList(
        { page: 1, page_size: 100, name: this.searchKbName },
        (res) => {
          this.loading = false;
          if (res.data && res.data.code === 0) {
            const pageData = res.data.data || {};
            this.knowledgeBases = pageData.list || [];
            if (this.selectedKb) {
              const updated = this.knowledgeBases.find((kb) => kb.datasetId === this.selectedKb.datasetId);
              this.selectedKb = updated || this.knowledgeBases[0] || null;
            } else if (this.knowledgeBases.length > 0) {
              this.selectKnowledgeBase(this.knowledgeBases[0]);
            }
          } else {
            this.$message.error(res.data?.msg || this.$t('knowledgeBaseManagement.getListFailed'));
          }
        },
        () => {
          this.loading = false;
          this.$message.error(this.$t('knowledgeBaseManagement.getListFailed'));
        }
      );
    },

    // RAG 模型名映射（列表接口只给 ragModelId），失败时静默降级
    loadRagModelNames() {
      if (!Api.model || typeof Api.model.getRAGModels !== 'function') return;
      Api.model.getRAGModels((res) => {
        const list = res && res.data && res.data.code === 0 ? res.data.data : null;
        if (!Array.isArray(list)) return;
        const names = {};
        list.forEach((model) => {
          if (model && model.id) names[model.id] = model.modelName;
        });
        this.ragModelNames = names;
      });
    },

    ragModelName(kb) {
      if (!kb) return 'RAGFlow';
      return this.ragModelNames[kb.ragModelId] || kb.ragModelName || kb.embeddingModel || 'RAGFlow';
    },

    numberText(value) {
      const num = Number(value || 0);
      return Number.isFinite(num) ? num.toLocaleString('zh-CN') : '0';
    },

    updatedLabel(kb) {
      const date = this.formatDate(kb.updatedAt || kb.createdAt);
      return date ? `更新于 ${date}` : '尚未更新';
    },

    selectKnowledgeBase(kb) {
      this.selectedKb = kb;
    },

    openDetail(kb) {
      this.selectKnowledgeBase(kb);
      this.$nextTick(() => {
        const el = this.$refs.kbDetail;
        if (el && typeof el.scrollIntoView === 'function') {
          el.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      });
    },

    refreshDocuments() {
      this.$refs.knowledgeBaseItem?.fetchDocuments();
    },

    handleSearchKb() {
      this.fetchKnowledgeBases();
    },

    showAddDialog() {
      if (this.isMemberOnly) return;
      this.dialogTitle = this.$t('knowledgeBaseManagement.addKnowledgeBase');
      this.knowledgeBaseForm = {
        id: null,
        datasetId: null,
        name: '',
        description: '',
        status: 1
      };
      this.dialogVisible = true;
    },

    editKnowledgeBase(kb) {
      if (this.isMemberOnly) return;
      this.dialogTitle = this.$t('knowledgeBaseManagement.editKnowledgeBase');
      this.knowledgeBaseForm = {
        id: kb.id,
        datasetId: kb.datasetId,
        name: kb.name,
        description: kb.description || '',
        status: kb.status,
        ragModelId: kb.ragModelId
      };
      this.dialogVisible = true;
    },

    handleStatusChange(kb, value) {
      if (this.isMemberOnly) return;
      const nextStatus = Number(value);
      this.$set(kb, 'status', nextStatus);
      const updateForm = {
        id: kb.id,
        datasetId: kb.datasetId,
        name: kb.name,
        description: kb.description,
        status: nextStatus
      };
      Api.knowledgeBase.updateKnowledgeBase(kb.datasetId, updateForm, (res) => {
        if (res.data && res.data.code !== 0) {
          this.fetchKnowledgeBases();
          this.$message.error(res.data?.msg || this.$t('knowledgeBaseManagement.updateFailed'));
        } else {
          this.$message.success(nextStatus === 1 ? this.$t('knowledgeBaseManagement.enabled') : this.$t('knowledgeBaseManagement.disabled'));
          if (this.selectedKb && this.selectedKb.datasetId === kb.datasetId) {
            this.selectedKb = { ...kb };
          }
        }
      }, () => {
        this.fetchKnowledgeBases();
        this.$message.error(this.$t('knowledgeBaseManagement.updateFailed'));
      });
    },

    deleteKnowledgeBase(kb) {
      if (this.isMemberOnly) return;
      this.$confirm(
        this.$t("knowledgeBaseManagement.confirmBatchDelete", {count: 1}),
        this.$t('message.warning'),
        {
          confirmButtonText: this.$t('knowledgeBaseDialog.confirm'),
          cancelButtonText: this.$t('knowledgeBaseDialog.cancel'),
          type: 'warning'
        }
      ).then(() => {
        Api.knowledgeBase.deleteKnowledgeBase(kb.datasetId, (res) => {
          if (res.data && res.data.code === 0) {
            this.$message.success(this.$t('knowledgeBaseManagement.batchDeleteSuccess', { count: 1 }));
            if (this.selectedKb && this.selectedKb.datasetId === kb.datasetId) {
              this.selectedKb = null;
            }
            this.fetchKnowledgeBases();
          } else {
            this.$message.error(res.data?.msg || this.$t('knowledgeBaseManagement.deleteFailed'));
          }
        }, (err) => {
          this.$message.error(err?.data?.msg || this.$t('knowledgeBaseManagement.deleteFailed'));
        });
      }).catch(() => {});
    },

    showUploadDialog() {
      if (this.isMemberOnly) return;
      this.uploadDialogVisible = true;
    },

    handleSubmit(form) {
      if (this.isMemberOnly) return;
      if (form.id) {
        Api.knowledgeBase.updateKnowledgeBase(form.datasetId, form, (res) => {
          if (res.data && res.data.code === 0) {
            this.dialogVisible = false;
            this.fetchKnowledgeBases();
            this.$message.success(this.$t('knowledgeBaseManagement.updateSuccess'));
          } else {
            this.$message.error(res.data?.msg || this.$t('knowledgeBaseManagement.updateFailed'));
          }
        }, (err) => {
          this.$message.error(err?.data?.msg || this.$t('knowledgeBaseManagement.updateFailed'));
        });
      } else {
        const createData = {
          name: form.name,
          description: form.description,
          status: form.status,
          ragModelId: form.ragModelId
        };
        Api.knowledgeBase.createKnowledgeBase(createData, (res) => {
          if (res.data && res.data.code === 0) {
            this.dialogVisible = false;
            this.fetchKnowledgeBases();
            this.$message.success(this.$t('knowledgeBaseManagement.addSuccess'));
          } else {
            this.$message.error(res.data?.msg || this.$t('knowledgeBaseManagement.addFailed'));
          }
        }, (err) => {
          this.$message.error(err?.data?.msg || this.$t('knowledgeBaseManagement.addFailed'));
        });
      }
    },

    handleUploadDialogClose() {
      if (this.$refs.uploadRef) {
        this.$refs.uploadRef.clearFiles();
      }
      this.selectedFilesList = [];
    },

    handleFileChange(file) {
      if (!file || !file.raw) return;
       // 文件上传前的验证
      const isLt10M = file.size / 1024 / 1024 < 10;
      if (!isLt10M) {
        this.$message.error(this.$t('knowledgeFileUpload.fileSizeExceeded'));
        return;
      }
      this.selectedFilesList.push({
        name: file.name,
        size: file.size,
        raw: file.raw
      });
    },

    removeSelectedFile(index) {
      this.selectedFilesList.splice(index, 1);
    },

    formatFileSize(bytes) {
      if (!bytes) return '0 B';
      const units = ['B', 'KB', 'MB', 'GB'];
      let i = 0;
      let size = bytes;
      while (size >= 1024 && i < units.length - 1) {
        size /= 1024;
        i++;
      }
      return size.toFixed(1) + ' ' + units[i];
    },

    handleBatchUploadSubmit() {
      if (this.isMemberOnly) return;
      if (this.selectedFilesList.length === 0) {
        this.$message.error(this.$t('knowledgeFileUpload.fileRequired'));
        return;
      }

      this.uploading = true;

      const uploadPromises = this.selectedFilesList.map(file => {
        return new Promise((resolve, reject) => {
          const formData = new FormData();
          formData.append('file', file.raw);

          Api.knowledgeBase.uploadDocument(this.selectedKb.datasetId, formData,
            ({ data }) => {
              if (data && data.code === 0) {
                resolve({ success: true, fileName: file.name });
              } else {
                reject({ success: false, fileName: file.name, error: data?.msg || this.$t('knowledgeFileUpload.uploadFailed') });
              }
            },
            (err) => {
              if (err && err.data) {
                reject({ success: false, fileName: file.name, error: err.data.msg || err.msg || this.$t('knowledgeFileUpload.uploadFailed') });
              } else {
                reject({ success: false, fileName: file.name, error: this.$t('knowledgeFileUpload.uploadFailed') });
              }
              console.error('上传文档失败:', err);
            }
          );
        });
      });

      Promise.all(uploadPromises.map(p => p.catch(e => e)))
        .then(results => {
          this.uploading = false;

          const successCount = results.filter(r => r.success).length;
          const failedCount = results.filter(r => !r.success).length;

          if (successCount > 0) {
            this.$message.success(this.$t('knowledgeFileUpload.uploadSuccess'));
          }

          if (failedCount > 0) {
            this.$message.error(this.$t('knowledgeFileUpload.uploadFailed'));
          }

          if (successCount > 0) {
            this.uploadDialogVisible = false;
            this.refreshDocuments();
          }
        })
        .catch(error => {
          this.uploading = false;
          this.$message.error(this.$t('knowledgeFileUpload.uploadFailed'));
          console.error(error);
        });
    },

    showRetrievalTestDialog() {
      // 召回测试为诊断工具，仅资源管理者可用（与后端 B1 收紧一致）
      if (this.isMemberOnly) return;
      this.retrievalTestForm.question = '';
      this.retrievalTestResult = null;
      this.retrievalTestDialogVisible = true;
    },

    runRetrievalTest() {
      if (this.isMemberOnly) return;
      if (this.retrievalTestLoading) return;
      if (!this.retrievalTestForm.question.trim()) {
        this.$message.error(this.$t('knowledgeFileUpload.testQuestionRequired'));
        return;
      }
      this.retrievalTestLoading = true;
      Api.knowledgeBase.retrievalTest(
        this.selectedKb.datasetId,
        { question: this.retrievalTestForm.question.trim() },
        ({ data }) => {
          this.retrievalTestLoading = false;
          if (data && data.code === 0) {
            this.retrievalTestResult = data.data || data;
          } else {
            this.$message.error(data?.msg || '召回测试失败');
          }
        },
        (err) => {
          this.retrievalTestLoading = false;
          this.$message.error(err?.data?.msg || '召回测试失败');
        }
      );
    },

    handleViewSlices(doc) {
      this.currentDocumentId = doc.id;
      this.currentDocumentName = doc.name;
      this.sliceDialogVisible = true;
      this.sliceCurrentPage = 1;
      this.fetchSlices();
    },

    fetchSlices() {
      if (!this.selectedKb || !this.currentDocumentId) return;
      this.sliceLoading = true;
      const params = {
        page: this.sliceCurrentPage,
        page_size: this.slicePageSize
      };
      Api.knowledgeBase.listChunks(
        this.selectedKb.datasetId,
        this.currentDocumentId,
        params,
        ({ data }) => {
          this.sliceLoading = false;
          if (data && data.code === 0) {
            const responseData = data.data;
            if (responseData && responseData.list) {
              this.sliceList = responseData.list;
              this.sliceTotal = responseData.total || responseData.list.length;
            } else if (responseData && responseData.chunks && Array.isArray(responseData.chunks)) {
              this.sliceList = responseData.chunks;
              this.sliceTotal = responseData.total || responseData.chunks.length;
            } else if (Array.isArray(responseData)) {
              this.sliceList = responseData;
              this.sliceTotal = responseData.length;
            } else {
              this.sliceList = [];
              this.sliceTotal = 0;
            }
          } else {
            this.$message.error(data?.msg || this.$t('knowledgeBaseManagement.getListFailed'));
            this.sliceList = [];
            this.sliceTotal = 0;
          }
        },
        (err) => {
          this.sliceLoading = false;
          if (err && err.data) {
            this.$message.error(err.data.msg || err.msg || this.$t('knowledgeBaseManagement.getListFailed'));
          } else {
            this.$message.error(this.$t('knowledgeBaseManagement.getListFailed'));
          }
          this.sliceList = [];
          this.sliceTotal = 0;
        }
      );
    },

    handleSliceSizeChange(val) {
      this.slicePageSize = val;
      this.sliceCurrentPage = 1;
      this.fetchSlices();
    },

    handleSlicePageChange(page) {
      this.sliceCurrentPage = page;
      this.fetchSlices();
    },

    getCardColorClass(index) {
      const colors = ['tone-blue', 'tone-mint', 'tone-warm', 'tone-violet', 'tone-sky', 'tone-slate'];
      return colors[index % colors.length];
    },

    getIconColor(index) {
      const colors = ['#2f6bff', '#1f9b7c', '#cf7c4a', '#7a5bd6', '#2f8fc4', '#6e7c92'];
      return colors[index % colors.length];
    },

    getStatusText(kb) {
      return Number(kb.status) === 1 ? this.$t('knowledgeBaseManagement.enabled') : this.$t('knowledgeBaseManagement.disabled');
    },

    formatDate(dateString) {
      if (!dateString) return '';
      const date = new Date(dateString);
      if (Number.isNaN(date.getTime())) return '';
      return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
    },
  }
};
</script>

<style lang="scss" scoped>
.kb-page {
  color: #15223c;
}

/* ========== 页头 ========== */
.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
}

.header-copy {
  min-width: 0;
}

.page-kicker {
  margin: 0 0 8px;
  color: #2f6bff;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.12em;
}

.page-header h1 {
  margin: 0;
  font-size: 31px;
  letter-spacing: -0.055em;
}

.page-sub {
  margin: 9px 0 0;
  display: flex;
  align-items: center;
  gap: 8px;
  color: #7b8697;
  font-size: 14px;
}

.dot-sep {
  width: 3px;
  height: 3px;
  border-radius: 50%;
  background: #c4cbd6;
}

.header-actions {
  flex: none;
  display: flex;
  align-items: center;
  gap: 10px;
}

.primary-action {
  height: 42px;
  padding: 0 18px;
  border-radius: 11px;
  font-size: 14px;
  font-weight: 700;
}

.readonly-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 12px;
  border: 1px solid #e2e7ef;
  border-radius: 10px;
  background: #f4f6fa;
  color: #6b7789;
  font-size: 13px;
  white-space: nowrap;
}

/* ========== 统计条 ========== */
.kb-stats {
  margin-top: 22px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.kb-stat {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px 18px;
  border: 1px solid #e8ecf2;
  border-radius: 18px;
  background: #fff;
}

.stat-copy {
  min-width: 0;
}

.stat-label {
  display: block;
  color: #8791a1;
  font-size: 12px;
}

.stat-value {
  display: block;
  margin-top: 6px;
  font-size: 25px;
  line-height: 1;
  letter-spacing: -0.04em;
}

.stat-value small {
  margin-left: 4px;
  color: #98a2b3;
  font-size: 12px;
  font-weight: 650;
  letter-spacing: 0;
}

.stat-note {
  display: block;
  margin-top: 7px;
  overflow: hidden;
  color: #47a98e;
  font-size: 11px;
  font-style: normal;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.stat-note.warm {
  color: #c9794a;
}

.stat-icon {
  margin-left: auto;
  width: 40px;
  height: 40px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 12px;
  color: #2f6bff;
  background: #eef4ff;
  font-size: 19px;
}

.stat-icon.mint {
  color: #1f9b7c;
  background: #eafaf4;
}

.stat-icon.warm {
  color: #cf7c4a;
  background: #fff3ea;
}

/* ========== 工具栏 ========== */
.kb-toolbar {
  margin-top: 18px;
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.kb-search {
  width: 286px;
}

.kb-search ::v-deep .el-input__inner {
  height: 38px;
  border-color: #e3e9f1;
  border-radius: 11px;
  font-size: 13px;
}

.soft-button {
  height: 38px;
  padding: 0 14px;
  border: 1px solid #e2e8f1;
  border-radius: 11px;
  background: #fff;
  color: #4a5771;
  font-size: 13px;
  font-weight: 650;
  box-shadow: 0 4px 12px rgba(24, 48, 88, 0.04);
}

.soft-button:hover,
.soft-button:focus {
  border-color: #c9d6ea;
  color: #243450;
  background: #fff;
}

.kb-filter {
  display: flex;
  gap: 4px;
  padding: 3px;
  border: 1px solid #e6ebf3;
  border-radius: 11px;
  background: #eef2f8;
}

.filter-tab {
  height: 30px;
  padding: 0 11px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: #6b7789;
  font-size: 12px;
  font-weight: 650;
  cursor: pointer;
  transition: background 0.16s, color 0.16s, box-shadow 0.16s;
}

.filter-tab:hover {
  color: #33425c;
}

.filter-tab.active {
  color: #2457d6;
  background: #fff;
  box-shadow: 0 3px 8px rgba(24, 48, 88, 0.08);
}

.filter-tab i {
  min-width: 17px;
  height: 16px;
  padding: 0 4px;
  display: grid;
  place-items: center;
  border-radius: 6px;
  background: #e9edf4;
  color: #7b8698;
  font-size: 10px;
  font-style: normal;
  font-weight: 700;
}

.filter-tab.active i {
  background: #e9f0ff;
  color: #2457d6;
}

.list-hint {
  margin-left: auto;
  color: #98a2b3;
  font-size: 12px;
}

/* ========== 卡片网格 ========== */
.kb-body {
  margin-top: 16px;
  min-height: 200px;
}

.kb-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.kb-card {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: 18px;
  border: 1px solid #e8edf3;
  border-radius: 19px;
  background: #fff;
  cursor: pointer;
  transition: border-color 0.2s, box-shadow 0.2s, transform 0.2s;
}

.kb-card:hover {
  border-color: #cdddef;
  box-shadow: 0 18px 40px rgba(24, 48, 88, 0.08);
  transform: translateY(-2px);
}

.kb-card.active {
  border-color: #6b80eb;
  box-shadow: 0 0 0 3px rgba(47, 107, 255, 0.1);
}

.kb-card.off {
  background: #fbfcfe;
  border-style: dashed;
}

.kb-card.off .kb-title h3,
.kb-card.off .kb-desc {
  color: #6d788c;
}

.card-top {
  display: flex;
  align-items: flex-start;
  gap: 11px;
}

.kb-icon {
  width: 42px;
  height: 42px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 13px;
}

.kb-icon ::v-deep svg {
  width: 21px;
  height: 21px;
}

.tone-blue {
  color: #2f6bff;
  background: linear-gradient(145deg, #eef4ff, #e3ecff);
}

.tone-mint {
  color: #1f9b7c;
  background: linear-gradient(145deg, #ecfbf6, #d9f6ec);
}

.tone-warm {
  color: #cf7c4a;
  background: linear-gradient(145deg, #fff4ec, #ffe8da);
}

.tone-violet {
  color: #7a5bd6;
  background: linear-gradient(145deg, #f3efff, #e8e0ff);
}

.tone-sky {
  color: #2f8fc4;
  background: linear-gradient(145deg, #ecf8ff, #dbefff);
}

.tone-slate {
  color: #6e7c92;
  background: linear-gradient(145deg, #f4f6fa, #e9edf4);
}

.kb-title {
  min-width: 0;
  flex: 1;
  padding-top: 1px;
}

.kb-title h3 {
  margin: 0;
  overflow: hidden;
  color: #1b2233;
  font-size: 14px;
  font-weight: 700;
  letter-spacing: -0.01em;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kb-title span {
  display: block;
  margin-top: 5px;
  color: #98a2b3;
  font-size: 11px;
}

.kb-state {
  flex: none;
  margin-left: auto;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
}

.kb-state ::v-deep .el-switch {
  height: 18px;
}

.pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 22px;
  padding: 0 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  white-space: nowrap;
}

.pill i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
}

.pill-on {
  color: #1f9b7c;
  background: #eafaf4;
  border: 1px solid #c8f0e4;
}

.pill-off {
  color: #8590a2;
  background: #f2f4f8;
  border: 1px solid #e4e8ef;
}

.kb-desc {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 37px;
  margin: 12px 0 0;
  color: #8791a1;
  font-size: 12px;
  line-height: 1.7;
  text-align: left;
}

.kb-warning {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 9px;
  border: 1px solid #ffd8c3;
  border-radius: 9px;
  background: #fff2e9;
  color: #b8602f;
  font-size: 11.5px;
}

.kb-warning span {
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.kb-meta {
  margin-top: 13px;
  padding: 9px 12px;
  display: flex;
  align-items: center;
  gap: 14px;
  border: 1px solid #eff2f7;
  border-radius: 12px;
  background: #f7f9fc;
}

.kb-meta > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.kb-meta span {
  color: #98a2b3;
  font-size: 10px;
}

.kb-meta b {
  color: #1b2233;
  font-size: 13px;
  font-weight: 720;
  letter-spacing: -0.02em;
}

.kb-meta b.is-zero {
  color: #b0b9c7;
}

.kb-meta .vr {
  width: 1px;
  height: 22px;
  background: #e7ecf3;
}

.kb-foot {
  margin-top: auto;
  padding-top: 14px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.model-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  overflow: hidden;
  color: #7b8698;
  font-size: 11px;
  font-weight: 650;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.model-tag i {
  flex: none;
  color: #9aa5b6;
  font-size: 13px;
}

.kb-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 6px;
}

.link-button {
  padding: 4px 2px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #2f6bff;
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
}

.link-button:hover {
  color: #1d55d6;
}

.soft-button.xs,
.danger-button.xs {
  height: 28px;
  padding: 0 10px;
  border-radius: 8px;
  font-size: 11.5px;
  font-weight: 680;
}

.danger-button {
  border: 1px solid #ffe0d3;
  background: #fff;
  color: #c4683c;
  cursor: pointer;
  transition: background 0.18s, border-color 0.18s;
}

.danger-button:hover {
  background: #fff4ee;
  border-color: #ffccb6;
}

/* ========== 空状态 ========== */
.kb-empty {
  padding: 56px 24px;
  border: 1px dashed #d9e1eb;
  border-radius: 20px;
  background: rgba(255, 255, 255, 0.72);
  text-align: center;
}

.empty-icon {
  width: 48px;
  height: 48px;
  margin: 0 auto 14px;
  display: grid;
  place-items: center;
  border-radius: 14px;
  background: #edf3ff;
  color: #2f6bff;
  font-size: 20px;
}

.kb-empty h2 {
  margin: 0;
  font-size: 18px;
}

.kb-empty p {
  margin: 9px 0 18px;
  color: #8791a1;
  font-size: 13px;
}

/* ========== 文档区 ========== */
.kb-detail {
  margin-top: 20px;
}

.kb-detail ::v-deep .doc-section {
  border: 1px solid #e8ecf2;
  border-radius: 18px;
  padding: 18px 20px;
}

.kb-detail ::v-deep .doc-section-title {
  font-size: 15px;
  font-weight: 700;
  color: #1b2233;
}

.kb-detail ::v-deep .doc-section-count {
  font-size: 12px;
  color: #98a2b3;
}

/* ========== Slice Dialog ========== */
.slice-management {
  display: flex;
  flex-direction: column;
}

.slice-content-container {
  flex: 1;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.slice-cards-container {
  flex: 1;
  overflow-y: auto;
  padding-right: 4px;

  &::-webkit-scrollbar {
    width: 6px;
  }
  &::-webkit-scrollbar-thumb {
    background: #e0e0e0;
    border-radius: 3px;
  }
}

.slice-card {
  background: #f8f9fa;
  margin-bottom: 12px;

  &:last-child {
    margin-bottom: 0;
  }
}

.slice-card-content {
  background: #fff;
  border: 1px solid #f0f0f0;
  border-radius: 8px;
  padding: 12px;
  text-align: left;

  .clice-index {
    color: #467afe;
    display: inline-block;
    padding: 4px 6px;
    background: #e6f0fe;
    border-radius: 4px;
  }
}

.content-text {
  font-size: 14px;
  line-height: 1.6;
  color: #333;
  white-space: pre-wrap;
  word-break: break-word;
}

.no-slice-data {
  flex: 1;
  min-height: 200px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.slice-pagination {
  margin-top: 20px;
  display: flex;
  justify-content: center;
}

/* ========== Selected Files List ========== */
.selected-files-section {
  margin-top: 16px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 16px;
  background-color: #f8f9fa;

  h4 {
    margin: 0 0 12px 0;
    font-size: 14px;
    font-weight: 600;
    color: #606266;
  }
}

.selected-files-list {
  max-height: 180px;
  overflow-y: auto;
}

.selected-file-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  background-color: white;
  border: 1px solid #e5e7eb;
  border-radius: 4px;
  margin-bottom: 8px;

  &:last-child {
    margin-bottom: 0;
  }

  .file-info {
    display: flex;
    align-items: center;
    flex: 1;

    .el-icon-document {
      color: #409eff;
      margin-right: 8px;
      font-size: 16px;
    }

    .file-name {
      font-size: 14px;
      color: #303133;
      margin-right: 12px;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      max-width: 300px;
    }

    .file-size {
      font-size: 12px;
      color: #909399;
    }
  }

  .remove-btn {
    color: #f56c6c;
    padding: 4px;

    &:hover {
      color: #f78989;
      background-color: #fef0f0;
      border-radius: 4px;
    }
  }
}

/* ========== Retrieval Test Dialog ========== */
.retrieval-test-form {
  display: flex;
  flex-direction: column;
  height: 100%;

  .retrieval-test-result {
    flex: 1;
    display: flex;
    flex-direction: column;
    min-height: 0;
  }

  .result-chunks {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
  }

  .result-chunk {
    border: 1px solid #e5e7eb;
    border-radius: 8px;
    padding: 14px;
    margin-bottom: 12px;
    display: flex;
    align-items: center;
    gap: 14px;

    .chunk-left {
      flex-shrink: 0;
      display: flex;
      align-items: center;

      .chunk-similarity {
        color: #409eff;
        white-space: nowrap;

        .similarity-label {
          color: #333;
          margin-bottom: 4px;
        }

        .similarity-value {
          text-align: left;
          margin-top: 4px;
          font-size: 16px;
          font-weight: 600;
          margin-bottom: 12px;
        }

        .similarity-progress {
          margin-top: 8px;

          ::v-deep(.el-progress-bar__outer) {
            border-radius: 3px;
            background-color: rgba(64, 158, 255, 0.1);
          }
          ::v-deep(.el-progress-bar__inner) {
            border-radius: 3px;
            background: #4a7cfd;
          }
        }
      }
    }

    .chunk-right {
      flex: 1;
      min-width: 0;

      .chunk-right-header {
        display: flex;
        justify-content: space-between;
        align-items: center;
        margin-bottom: 8px;

        .chunk-source {
          font-size: 14px;
          font-weight: 600;
        }

        .chunk-index {
          color: #467afe;
          display: inline-block;
          padding: 4px 6px;
          background: #e6f0fe;
          border-radius: 4px;
        }
      }

      .chunk-content {
        text-align: left;
        white-space: normal;
        background: #fff;
        border-radius: 4px;
        font-size: 14px;
        line-height: 1.6;
        > p {
          margin: 0;
        }
      }
    }
  }
}

@media (max-width: 1360px) {
  .kb-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 960px) {
  .kb-stats {
    grid-template-columns: 1fr;
  }

  .kb-grid {
    grid-template-columns: 1fr;
  }

  .page-header {
    align-items: flex-start;
    flex-direction: column;
  }

  .kb-search {
    width: 100%;
  }

  .list-hint {
    width: 100%;
    margin-left: 0;
  }
}
</style>

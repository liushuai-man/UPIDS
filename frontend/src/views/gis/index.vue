<template>
  <div class="gis-page">
    <!-- 左侧控制面板 -->
    <div class="control-panel" :class="{ collapsed: panelCollapsed }">
      <el-card shadow="never" class="panel-card" v-show="!panelCollapsed">
        <template #header>
          <span class="panel-title">图层控制</span>
        </template>

        <!-- 地图底图选择 -->
        <div class="layer-toggle">
          <div class="layer-label">地图底图</div>
          <el-select
            v-model="currentTileLayer"
            size="small"
            style="width: 100%"
            @change="onTileLayerChange"
          >
            <el-option label="高德地图" value="gaode" />
            <el-option label="CARTO浅色" value="carto-light" />
            <el-option label="OpenStreetMap" value="osm" />
          </el-select>
        </div>

        <el-divider />

        <div class="layer-toggle">
          <el-checkbox v-model="showPipelineLayer" @change="onLayerChange">
            管线图层
          </el-checkbox>
          <div v-if="showPipelineLayer" class="layer-options">
            <el-slider
              v-model="pipelineOpacity"
              :min="0"
              :max="100"
              :step="10"
              size="small"
              @change="onStyleChange"
            />
            <span class="opacity-label">透明度: {{ pipelineOpacity }}%</span>
          </div>
        </div>

        <div class="layer-toggle">
          <el-checkbox v-model="showDefectLayer" @change="onLayerChange">
            缺陷图层
          </el-checkbox>
          <div v-if="showDefectLayer" class="layer-options">
            <el-slider
              v-model="defectOpacity"
              :min="0"
              :max="100"
              :step="10"
              size="small"
              @change="onStyleChange"
            />
            <span class="opacity-label">透明度: {{ defectOpacity }}%</span>
          </div>
        </div>

        <div class="layer-toggle">
          <el-checkbox v-model="showAlertLayer" @change="onLayerChange">
            告警图层
          </el-checkbox>
        </div>

        <el-divider />

        <div class="panel-title" style="margin-bottom: 12px">缺陷筛选</div>

        <el-form label-position="top" size="small">
          <el-form-item label="缺陷类型">
            <el-select
              v-model="filterDefectType"
              placeholder="全部类型"
              clearable
              @change="onFilterChange"
            >
              <el-option label="裂缝" value="crack" />
              <el-option label="腐蚀" value="corrosion" />
              <el-option label="断裂" value="fracture" />
            </el-select>
          </el-form-item>

          <el-form-item label="严重等级">
            <el-slider
              v-model="filterSeverityRange"
              range
              :min="1"
              :max="5"
              :step="1"
              show-stops
              show-tooltip
              @change="onFilterChange"
            />
          </el-form-item>
        </el-form>

        <el-button
          type="primary"
          style="width: 100%; margin-top: 8px"
          @click="refreshData"
        >
          <el-icon><Refresh /></el-icon>
          刷新数据
        </el-button>

        <el-divider />

        <div class="legend">
          <div class="panel-title" style="margin-bottom: 8px">图例</div>
          <div class="legend-item">
            <span class="legend-line" style="background: #409eff"></span> 管线
          </div>
          <div class="legend-item">
            <span class="legend-dot" style="background: #f56c6c"></span>
            高等级缺陷 (4-5)
          </div>
          <div class="legend-item">
            <span class="legend-dot" style="background: #e6a23c"></span>
            中等级缺陷 (2-3)
          </div>
          <div class="legend-item">
            <span class="legend-dot" style="background: #67c23a"></span>
            低等级缺陷 (1)
          </div>
          <div class="legend-item">
            <span
              class="legend-dot"
              style="background: #909399; border: 2px solid #f56c6c"
            ></span>
            告警点
          </div>
        </div>

        <el-divider />

        <div class="data-stats">
          <div class="panel-title" style="margin-bottom: 8px">数据统计</div>
          <div class="stat-item">
            <span class="stat-label">管线数:</span>
            <span class="stat-value">{{ stats.pipelineCount }}</span>
          </div>
          <div class="stat-item">
            <span class="stat-label">缺陷数:</span>
            <span class="stat-value">{{ stats.defectCount }}</span>
          </div>
          <div class="stat-item">
            <span class="stat-label">告警数:</span>
            <span class="stat-value">{{ stats.alertCount }}</span>
          </div>
        </div>
      </el-card>
    </div>

    <!-- 图层控制切换按钮 -->
    <el-button
      class="panel-toggle-btn"
      circle
      size="small"
      @click="panelCollapsed = !panelCollapsed"
    >
      <el-icon>
        <Expand v-if="panelCollapsed" />
        <Fold v-else />
      </el-icon>
    </el-button>

    <!-- 地图工具栏 -->
    <div class="map-toolbar">
      <el-button-group>
        <el-tooltip content="缩放至全部" placement="top">
          <el-button size="small" @click="fitAll">
            <el-icon><FullScreen /></el-icon>
          </el-button>
        </el-tooltip>
        <el-tooltip content="清除选择" placement="top">
          <el-button size="small" @click="clearSelection">
            <el-icon><Close /></el-icon>
          </el-button>
        </el-tooltip>
      </el-button-group>
    </div>

    <!-- 地图区域 -->
    <div class="map-area">
      <GisMap
        ref="gisMapRef"
        :center="mapCenter"
        :zoom="mapZoom"
        :pipelines="pipelineData"
        :defects="defectData"
        :pipeline-opacity="pipelineOpacity / 100"
        :defect-opacity="defectOpacity / 100"
        @click-pipeline="onPipelineClick"
        @click-defect="onDefectClick"
        @map-ready="onMapReady"
      />
    </div>

    <!-- 管线详情弹窗 -->
    <el-dialog v-model="pipelineDialogVisible" title="管线详情" width="520px">
      <template v-if="selectedPipeline">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="编号">{{
            selectedPipeline.pipelineId
          }}</el-descriptions-item>
          <el-descriptions-item label="名称">{{
            selectedPipeline.pipelineName
          }}</el-descriptions-item>
          <el-descriptions-item label="材质">{{
            selectedPipeline.materialType || '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="管径">{{
            selectedPipeline.diameter ? selectedPipeline.diameter + 'mm' : '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="区域">{{
            selectedPipeline.regionCode || '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag
              :type="selectedPipeline.status === 1 ? 'success' : 'danger'"
              size="small"
            >
              {{ selectedPipeline.status === 1 ? '正常' : '停用' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="安装时间">{{
            selectedPipeline.installTime || '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="缺陷数">
            <span
              :class="{
                'text-danger font-bold':
                  (selectedPipeline.defectCount || 0) > 0,
              }"
            >
              {{ selectedPipeline.defectCount ?? 0 }}
            </span>
          </el-descriptions-item>
        </el-descriptions>

        <el-divider />
        <div class="dialog-actions">
          <el-button
            type="primary"
            @click="goToPipelineDetail(selectedPipeline.pipelineId)"
          >
            <el-icon><ArrowRight /></el-icon>
            查看完整详情
          </el-button>
          <el-button @click="goToInspection(selectedPipeline.pipelineId)">
            <el-icon><Search /></el-icon>
            查看巡检记录
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 缺陷详情弹窗 -->
    <el-dialog v-model="defectDialogVisible" title="缺陷详情" width="450px">
      <template v-if="selectedDefect">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="缺陷ID">{{
            selectedDefect.defectId
          }}</el-descriptions-item>
          <el-descriptions-item label="所属管线">{{
            selectedDefect.pipelineId
          }}</el-descriptions-item>
          <el-descriptions-item label="缺陷类型">
            <el-tag :type="defectTagType(selectedDefect.defectType)">{{
              defectTypeLabel(selectedDefect.defectType)
            }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="严重等级">
            <el-rate v-model="selectedDefect.severityLevel" disabled :max="5" />
          </el-descriptions-item>
          <el-descriptions-item label="置信度">
            <el-progress
              :percentage="
                Math.round((selectedDefect.confidenceScore || 0) * 100)
              "
              :color="
                selectedDefect.confidenceScore >= 0.8 ? '#67c23a' : '#e6a23c'
              "
            />
          </el-descriptions-item>
          <el-descriptions-item label="检测来源">
            <el-tag
              :type="selectedDefect.source === 'ai' ? 'primary' : 'info'"
              size="small"
            >
              {{ selectedDefect.source === 'ai' ? 'AI检测' : '人工标注' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="检测时间">{{
            selectedDefect.detectedAt
          }}</el-descriptions-item>
          <el-descriptions-item label="修复状态">
            <el-tag
              :type="selectedDefect.resolved ? 'success' : 'info'"
              size="small"
            >
              {{ selectedDefect.resolved ? '已修复' : '未修复' }}
            </el-tag>
          </el-descriptions-item>
        </el-descriptions>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, onBeforeUnmount } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import {
  Refresh,
  Expand,
  Fold,
  ArrowRight,
  Search,
  FullScreen,
  Close,
} from '@element-plus/icons-vue';
import GisMap from '@/components/GisMap.vue';
import { getPipelinesGeoJSON } from '@/api/pipeline';
import { getDefectsGeoJSON } from '@/api/defect';
import { getAlertList } from '@/api/alert';
import type {
  GeoJSONFeatureCollection,
  GeoJSONFeature,
  PipelineVO,
  DefectVO,
} from '@/types/api';
import './style.css';

const router = useRouter();
const gisMapRef = ref<InstanceType<typeof GisMap>>();
const panelCollapsed = ref(false);
const currentTileLayer = ref('gaode');

const mapCenter = ref<[number, number]>([39.9, 116.4]);
const mapZoom = ref(12);

// 图层控制
const showPipelineLayer = ref(true);
const showDefectLayer = ref(true);
const showAlertLayer = ref(false);
const pipelineOpacity = ref(80);
const defectOpacity = ref(90);

// 筛选条件
const filterDefectType = ref('');
const filterSeverityRange = ref<[number, number]>([1, 5]);

// 数据
const pipelineData = ref<GeoJSONFeatureCollection | null>(null);
const defectData = ref<GeoJSONFeatureCollection | null>(null);

// 统计数据
const stats = reactive({
  pipelineCount: 0,
  defectCount: 0,
  alertCount: 0,
});

// 弹窗
const pipelineDialogVisible = ref(false);
const defectDialogVisible = ref(false);
const selectedPipeline = ref<PipelineVO | null>(null);
const selectedDefect = ref<DefectVO | null>(null);

const isLoading = ref(false);
let debounceTimer: ReturnType<typeof setTimeout> | null = null;

const defectTypeLabel = (type: string) => {
  const map: Record<string, string> = {
    crack: '裂缝',
    corrosion: '腐蚀',
    fracture: '断裂',
    none: '无缺陷',
  };
  return map[type] || type;
};

const defectTagType = (type: string) => {
  const map: Record<string, string> = {
    crack: 'danger',
    corrosion: 'warning',
    fracture: 'danger',
  };
  return (map[type] || 'info') as any;
};

const debounceLoadData = () => {
  if (debounceTimer) {
    clearTimeout(debounceTimer);
  }
  debounceTimer = setTimeout(() => {
    loadData();
  }, 300);
};

const isFirstLoad = ref(true);

const loadData = async () => {
  if (isLoading.value) return;

  isLoading.value = true;

  // 首次加载不使用bounds过滤，后续使用当前视口bounds
  let bounds;
  if (isFirstLoad.value) {
    bounds = undefined; // 不传bounds，后端返回所有数据
    isFirstLoad.value = false;
  } else {
    bounds = gisMapRef.value?.getBounds() || {
      minLng: 73,
      minLat: 18,
      maxLng: 135,
      maxLat: 53,
    };
  }

  try {
    if (showPipelineLayer.value) {
      const params: any = bounds ? { ...bounds } : {};
      const res = await getPipelinesGeoJSON(params);
      pipelineData.value = res.data;
      stats.pipelineCount = res.data.features?.length || 0;
    } else {
      pipelineData.value = null;
      stats.pipelineCount = 0;
    }
  } catch (e) {
    console.error('加载管线数据失败:', e);
  }

  try {
    if (showDefectLayer.value) {
      const params: any = bounds ? { ...bounds } : {};
      if (filterDefectType.value) params.defectType = filterDefectType.value;
      if (filterSeverityRange.value[0] > 1)
        params.minSeverity = filterSeverityRange.value[0];
      if (filterSeverityRange.value[1] < 5)
        params.maxSeverity = filterSeverityRange.value[1];
      const res = await getDefectsGeoJSON(params);
      defectData.value = res.data;
      stats.defectCount = res.data.features?.length || 0;
    } else {
      defectData.value = null;
      stats.defectCount = 0;
    }
  } catch (e) {
    console.error('加载缺陷数据失败:', e);
  }

  isLoading.value = false;
};

const loadAlertCount = async () => {
  try {
    const res = await getAlertList({ page: 1, pageSize: 1, isRead: false });
    stats.alertCount = res.data.total || 0;
  } catch {}
};

const onLayerChange = () => {
  debounceLoadData();
};

const onTileLayerChange = (layer: string) => {
  // 通知GisMap组件切换底图
  if (gisMapRef.value) {
    (gisMapRef.value as any).switchTileLayer?.(layer);
  }
  ElMessage.success('已切换地图底图');
};

const onStyleChange = () => {
  if (gisMapRef.value) {
    gisMapRef.value.updateStyles?.({
      pipelineOpacity: pipelineOpacity.value / 100,
      defectOpacity: defectOpacity.value / 100,
    });
  }
};

const onFilterChange = () => {
  debounceLoadData();
};

const refreshData = () => {
  loadData();
  loadAlertCount();
  ElMessage.success('数据已刷新');
};

const fitAll = () => {
  if (gisMapRef.value) {
    gisMapRef.value.fitAll?.();
  }
};

const clearSelection = () => {
  selectedPipeline.value = null;
  selectedDefect.value = null;
  pipelineDialogVisible.value = false;
  defectDialogVisible.value = false;
};

const onPipelineClick = (feature: GeoJSONFeature) => {
  const p = feature.properties as any;
  selectedPipeline.value = {
    pipelineId: p.pipelineId,
    pipelineName: p.pipelineName,
    materialType: p.materialType,
    diameter: p.diameter,
    defectCount: p.defectCount,
    regionCode: p.regionCode,
    status: p.status,
    installTime: p.installTime,
  } as PipelineVO;
  pipelineDialogVisible.value = true;
};

const onDefectClick = (feature: GeoJSONFeature) => {
  const p = feature.properties as any;
  selectedDefect.value = {
    defectId: p.defectId,
    pipelineId: p.pipelineId,
    defectType: p.defectType,
    severityLevel: p.severityLevel,
    confidenceScore: p.confidenceScore || 0,
    source: p.source || '-',
    detectedAt: p.detectedAt || '-',
    resolved: p.resolved === true || p.resolved === 'true',
  } as DefectVO;
  defectDialogVisible.value = true;
};

const onMapReady = () => {
  loadData();
  loadAlertCount();
};

const goToPipelineDetail = (pipelineId: string) => {
  router.push(`/pipeline/detail/${pipelineId}`);
  pipelineDialogVisible.value = false;
};

const goToInspection = (pipelineId: string) => {
  router.push(`/inspection?keyword=${pipelineId}`);
  pipelineDialogVisible.value = false;
};

onMounted(() => {});

onBeforeUnmount(() => {
  if (debounceTimer) {
    clearTimeout(debounceTimer);
    debounceTimer = null;
  }
});
</script>

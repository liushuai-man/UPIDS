<template>
  <div class="user-dashboard">
    <!-- 欢迎区域 -->
    <div class="welcome-section">
      <div class="welcome-text">
        <h2>欢迎回来，{{ userStore.userInfo?.realName || '用户' }}</h2>
        <p class="welcome-desc">今天是 {{ today }}，祝您工作愉快！</p>
      </div>
      <div class="quick-actions">
        <el-button type="primary" size="large" @click="$router.push('/gis')">
          <el-icon><Location /></el-icon>
          GIS地图
        </el-button>
        <el-button type="success" size="large" @click="$router.push('/inspection')">
          <el-icon><Document /></el-icon>
          巡检记录
        </el-button>
        <el-button type="warning" size="large" @click="$router.push('/my-tasks')">
          <el-icon><Finished /></el-icon>
          维修任务
        </el-button>
      </div>
    </div>

    <!-- 统计卡片 -->
    <el-row :gutter="20" class="stat-cards">
      <el-col :span="8">
        <el-card shadow="hover" class="stat-card pending">
          <div class="stat-icon">
            <el-icon :size="32"><Warning /></el-icon>
          </div>
          <div class="stat-info">
            <div class="stat-value">{{ stats.pendingTasks }}</div>
            <div class="stat-label">待处理任务</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover" class="stat-card progress">
          <div class="stat-icon">
            <el-icon :size="32"><Loading /></el-icon>
          </div>
          <div class="stat-info">
            <div class="stat-value">{{ stats.dispatchedTasks }}</div>
            <div class="stat-label">处理中任务</div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover" class="stat-card completed">
          <div class="stat-icon">
            <el-icon :size="32"><CircleCheck /></el-icon>
          </div>
          <div class="stat-info">
            <div class="stat-value">{{ stats.completedTasks }}</div>
            <div class="stat-label">已完成任务</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 主要内容区 -->
    <el-row :gutter="20" class="main-content">
      <!-- 待处理任务 -->
      <el-col :span="12">
        <el-card shadow="never" class="content-card">
          <template #header>
            <div class="card-header">
              <span class="card-title">待处理维修任务</span>
              <el-button type="primary" link @click="$router.push('/my-tasks')">
                查看全部
              </el-button>
            </div>
          </template>
          <div class="task-list" v-loading="loading">
            <div
              v-for="task in pendingTasks"
              :key="task.alertId"
              class="task-item"
              @click="$router.push('/my-tasks')"
            >
              <div class="task-info">
                <div class="task-pipeline">
                  <el-icon><Connection /></el-icon>
                  {{ task.pipelineId }}
                </div>
                <div class="task-message">{{ task.alertMessage }}</div>
              </div>
              <div class="task-meta">
                <el-tag :type="getLevelTagType(task.alertLevel)" size="small">
                  {{ getLevelLabel(task.alertLevel) }}
                </el-tag>
                <span class="task-time">{{ formatTime(task.triggeredAt) }}</span>
              </div>
            </div>
            <el-empty v-if="!loading && pendingTasks.length === 0" description="暂无待处理任务" />
          </div>
        </el-card>
      </el-col>

      <!-- 最近巡检记录 -->
      <el-col :span="12">
        <el-card shadow="never" class="content-card">
          <template #header>
            <div class="card-header">
              <span class="card-title">最近巡检记录</span>
              <el-button type="primary" link @click="$router.push('/inspection')">
                查看全部
              </el-button>
            </div>
          </template>
          <div class="record-list" v-loading="recordLoading">
            <div
              v-for="record in recentRecords"
              :key="record.recordId"
              class="record-item"
              @click="$router.push('/inspection')"
            >
              <div class="record-info">
                <div class="record-image">
                  <el-icon><Picture /></el-icon>
                  {{ record.imageName }}
                </div>
                <div class="record-result">
                  <el-tag
                    v-if="record.detectionResult"
                    :type="getResultTagType(record.detectionResult)"
                    size="small"
                  >
                    {{ getResultLabel(record.detectionResult) }}
                  </el-tag>
                  <span v-else class="text-muted">待检测</span>
                  <span v-if="record.confidenceScore" class="confidence">
                    {{ (record.confidenceScore * 100).toFixed(0) }}%
                  </span>
                </div>
              </div>
              <div class="record-time">{{ formatTime(record.createdAt) }}</div>
            </div>
            <el-empty v-if="!recordLoading && recentRecords.length === 0" description="暂无巡检记录" />
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- GIS地图预览 -->
    <el-card shadow="never" class="map-preview-card">
      <template #header>
        <div class="card-header">
          <span class="card-title">GIS地图概览</span>
          <el-button type="primary" @click="$router.push('/gis')">
            进入全屏地图
            <el-icon><ArrowRight /></el-icon>
          </el-button>
        </div>
      </template>
      <div class="map-preview" @click="$router.push('/gis')">
        <div class="map-placeholder">
          <el-icon :size="48"><Location /></el-icon>
          <p>点击进入GIS地图查看管线分布</p>
          <div class="map-stats">
            <span>管线总数: {{ mapStats.pipelineCount }}</span>
            <span>缺陷点数: {{ mapStats.defectCount }}</span>
          </div>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { useUserStore } from '@/stores/user';
import { getMyTasks } from '@/api/alert';
import { getInspectionList } from '@/api/inspection';
import { getPipelinesGeoJSON } from '@/api/pipeline';
import { formatDateTime } from '@/utils/format';
import {
  Location,
  Document,
  Finished,
  Warning,
  Loading,
  CircleCheck,
  Connection,
  Picture,
  ArrowRight,
} from '@element-plus/icons-vue';

const userStore = useUserStore();
const loading = ref(false);
const recordLoading = ref(false);

const today = new Date().toLocaleDateString('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long',
});

const stats = reactive({
  pendingTasks: 0,
  dispatchedTasks: 0,
  completedTasks: 0,
});

const mapStats = reactive({
  pipelineCount: 0,
  defectCount: 0,
});

const pendingTasks = ref<any[]>([]);
const recentRecords = ref<any[]>([]);

const getLevelTagType = (level: number) => {
  const map: Record<number, string> = {
    1: 'info',
    2: '',
    3: 'warning',
    4: 'danger',
    5: 'danger',
  };
  return (map[level] || 'info') as any;
};

const getLevelLabel = (level: number) => {
  const map: Record<number, string> = {
    1: '低',
    2: '中低',
    3: '中',
    4: '高',
    5: '极高',
  };
  return map[level] || `${level}级`;
};

const getResultTagType = (result: string) => {
  const map: Record<string, string> = {
    crack: 'danger',
    corrosion: 'warning',
    fracture: 'danger',
    deformation: 'warning',
    leakage: 'danger',
    blockage: 'warning',
    none: 'success',
    normal: 'success',
  };
  return (map[result] || 'info') as any;
};

const getResultLabel = (result: string) => {
  const map: Record<string, string> = {
    crack: '裂缝',
    corrosion: '腐蚀',
    fracture: '断裂',
    deformation: '变形',
    leakage: '泄漏',
    blockage: '堵塞',
    none: '无缺陷',
    normal: '正常',
  };
  return map[result] || result;
};

const formatTime = (time: string) => {
  if (!time) return '';
  return formatDateTime(time);
};

const fetchStats = async () => {
  loading.value = true;
  try {
    // 获取待处理任务
    const pendingRes = await getMyTasks({ page: 1, pageSize: 5, status: 'dispatched' });
    pendingTasks.value = pendingRes.data.list || [];
    stats.dispatchedTasks = pendingRes.data.total || 0;

    // 获取待处理数量
    const allRes = await getMyTasks({ page: 1, pageSize: 1 });
    stats.pendingTasks = allRes.data.total || 0;

    // 获取已完成数量
    const completedRes = await getMyTasks({ page: 1, pageSize: 1, status: 'completed' });
    stats.completedTasks = completedRes.data.total || 0;
  } catch (error) {
    console.error('获取任务统计失败:', error);
  } finally {
    loading.value = false;
  }
};

const fetchRecentRecords = async () => {
  recordLoading.value = true;
  try {
    const res = await getInspectionList({ page: 1, pageSize: 5 });
    recentRecords.value = res.data.list || [];
  } catch (error) {
    console.error('获取巡检记录失败:', error);
  } finally {
    recordLoading.value = false;
  }
};

const fetchMapStats = async () => {
  try {
    const res = await getPipelinesGeoJSON({});
    mapStats.pipelineCount = res.data.features?.length || 0;
  } catch (error) {
    console.error('获取地图统计失败:', error);
  }
};

onMounted(() => {
  fetchStats();
  fetchRecentRecords();
  fetchMapStats();
});
</script>

<style scoped>
.user-dashboard {
  padding: 20px;
  background: #f5f7fa;
  min-height: 100%;
}

.welcome-section {
  background: linear-gradient(135deg, #409eff 0%, #66b1ff 100%);
  border-radius: 12px;
  padding: 30px;
  margin-bottom: 20px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: white;
}

.welcome-text h2 {
  margin: 0 0 8px 0;
  font-size: 24px;
  font-weight: 600;
}

.welcome-desc {
  margin: 0;
  opacity: 0.9;
  font-size: 14px;
}

.quick-actions {
  display: flex;
  gap: 12px;
}

.stat-cards {
  margin-bottom: 20px;
}

.stat-card {
  border-radius: 8px;
  overflow: hidden;
}

.stat-card :deep(.el-card__body) {
  display: flex;
  align-items: center;
  padding: 20px;
  gap: 16px;
}

.stat-icon {
  width: 60px;
  height: 60px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: white;
}

.stat-card.pending .stat-icon {
  background: linear-gradient(135deg, #e6a23c 0%, #f0c78a 100%);
}

.stat-card.progress .stat-icon {
  background: linear-gradient(135deg, #409eff 0%, #79bbff 100%);
}

.stat-card.completed .stat-icon {
  background: linear-gradient(135deg, #67c23a 0%, #95d475 100%);
}

.stat-info {
  flex: 1;
}

.stat-value {
  font-size: 28px;
  font-weight: 700;
  color: #303133;
  line-height: 1;
}

.stat-label {
  font-size: 14px;
  color: #909399;
  margin-top: 4px;
}

.main-content {
  margin-bottom: 20px;
}

.content-card {
  border-radius: 8px;
  height: 400px;
  display: flex;
  flex-direction: column;
}

.content-card :deep(.el-card__body) {
  flex: 1;
  overflow-y: auto;
  padding: 0;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.card-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.task-list,
.record-list {
  padding: 12px;
}

.task-item,
.record-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px;
  border-radius: 8px;
  margin-bottom: 8px;
  background: #f5f7fa;
  cursor: pointer;
  transition: all 0.2s;
}

.task-item:hover,
.record-item:hover {
  background: #ecf5ff;
  transform: translateX(4px);
}

.task-info,
.record-info {
  flex: 1;
  min-width: 0;
}

.task-pipeline,
.record-image {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 500;
  color: #303133;
  margin-bottom: 4px;
}

.task-message {
  font-size: 12px;
  color: #606266;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.record-result {
  display: flex;
  align-items: center;
  gap: 8px;
}

.confidence {
  font-size: 12px;
  color: #909399;
}

.task-meta,
.record-time {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

.task-time,
.record-time {
  font-size: 12px;
  color: #909399;
}

.map-preview-card {
  border-radius: 8px;
}

.map-preview {
  height: 200px;
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;
  background: linear-gradient(135deg, #e8f4fd 0%, #d1ecf9 100%);
  transition: all 0.3s;
}

.map-preview:hover {
  transform: scale(1.01);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.1);
}

.map-placeholder {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #409eff;
}

.map-placeholder p {
  margin: 12px 0 8px;
  font-size: 16px;
  color: #606266;
}

.map-stats {
  display: flex;
  gap: 24px;
  font-size: 14px;
  color: #909399;
}

.text-muted {
  color: #c0c4cc;
  font-size: 12px;
}
</style>

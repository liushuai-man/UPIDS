<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span class="card-title">我的维修任务</span>
          <el-tag type="info" size="small">共 {{ pagination.total }} 条</el-tag>
        </div>
      </template>

      <!-- 筛选栏 -->
      <el-form :inline="true" :model="filters" class="filter-section">
        <el-form-item label="任务状态">
          <el-select
            v-model="filters.status"
            placeholder="全部状态"
            clearable
            style="width: 130px"
          >
            <el-option label="已派遣" value="dispatched" />
            <el-option label="已完成" value="completed" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="fetchList">
            <el-icon><Search /></el-icon>
            查询
          </el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 任务列表 -->
      <el-table :data="taskList" v-loading="loading" stripe border>
        <el-table-column prop="alertId" label="任务ID" width="80" />
        <el-table-column prop="pipelineId" label="管线编号" width="140" />
        <el-table-column label="预警等级" width="100">
          <template #default="{ row }">
            <el-tag :type="getLevelTagType(row.alertLevel)" size="small">
              {{ getLevelLabel(row.alertLevel) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          prop="alertMessage"
          label="缺陷描述"
          min-width="200"
          show-overflow-tooltip
        />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag
              :type="row.status === 'completed' ? 'success' : 'warning'"
              size="small"
            >
              {{ row.status === 'completed' ? '已完成' : '已派遣' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="派遣时间" width="180">
          <template #default="{ row }">
            {{ formatDateTime(row.dispatchedAt) }}
          </template>
        </el-table-column>
        <el-table-column label="完成时间" width="180">
          <template #default="{ row }">
            {{ row.completedAt ? formatDateTime(row.completedAt) : '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'dispatched'"
              type="success"
              size="small"
              @click="handleComplete(row)"
            >
              标记完成
            </el-button>
            <el-tag v-else type="success" size="small">已完成</el-tag>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <el-pagination
        v-model:current-page="pagination.page"
        v-model:page-size="pagination.pageSize"
        :total="pagination.total"
        :page-sizes="[10, 20, 50]"
        class="pagination"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="fetchList"
        @current-change="fetchList"
      />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Search } from '@element-plus/icons-vue';
import { getMyTasks, completeRepair } from '@/api/alert';
import { formatDateTime } from '@/utils/format';

const loading = ref(false);
const taskList = ref<any[]>([]);

const filters = reactive({
  status: '',
});

const pagination = reactive({
  page: 1,
  pageSize: 20,
  total: 0,
});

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

const fetchList = async () => {
  loading.value = true;
  try {
    const params: any = {
      page: pagination.page,
      pageSize: pagination.pageSize,
    };
    if (filters.status) params.status = filters.status;

    const res = await getMyTasks(params);
    taskList.value = res.data.list || [];
    pagination.total = res.data.total || 0;
  } catch {
    ElMessage.error('获取任务列表失败');
  } finally {
    loading.value = false;
  }
};

const handleReset = () => {
  filters.status = '';
  pagination.page = 1;
  fetchList();
};

const handleComplete = async (row: any) => {
  try {
    await ElMessageBox.confirm('确认已完成该维修任务？', '确认', {
      type: 'warning',
    });
    await completeRepair(row.alertId);
    row.status = 'completed';
    row.completedAt = new Date().toISOString();
    ElMessage.success('已标记为完成');
  } catch (e: any) {
    if (e !== 'cancel') {
      ElMessage.error('操作失败');
    }
  }
};

onMounted(() => {
  fetchList();
});
</script>

<style scoped>
.page-container {
  padding: 16px;
  height: 100%;
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.card-title {
  font-size: 16px;
  font-weight: 600;
}

.filter-section {
  margin-bottom: 16px;
}

.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>

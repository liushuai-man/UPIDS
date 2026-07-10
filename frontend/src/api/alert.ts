import { get, put } from '@/utils/request';
import type { AlertVO, PageQuery, PageResult, ApiResult } from '@/types/api';

// 获取预警列表
export function getAlertList(
  params?: PageQuery & {
    isRead?: boolean;
    alertType?: string;
    pipelineId?: string;
    minLevel?: number;
    startTime?: string;
    endTime?: string;
    status?: string;
  }
): Promise<ApiResult<PageResult<AlertVO>>> {
  return get<PageResult<AlertVO>>('/api/alerts', params);
}

// 获取未读预警数量
export function getUnreadCount(): Promise<ApiResult<{ count: number }>> {
  return get<{ count: number }>('/api/alerts/unread-count');
}

// 标记单条预警已读
export function markAlertAsRead(alertId: number): Promise<ApiResult<void>> {
  return put<void>(`/api/alerts/${alertId}/read`);
}

// 全部标记已读
export function markAllAlertsAsRead(): Promise<
  ApiResult<{ updatedCount: number }>
> {
  return put<{ updatedCount: number }>('/api/alerts/read-all');
}

// 派遣维修（管理员）
export function dispatchRepair(alertId: number): Promise<ApiResult<void>> {
  return put<void>(`/api/alerts/${alertId}/dispatch`);
}

// 完成维修（普通用户）
export function completeRepair(alertId: number): Promise<ApiResult<void>> {
  return put<void>(`/api/alerts/${alertId}/complete`);
}

// 获取我的任务列表
export function getMyTasks(
  params?: PageQuery & {
    status?: string;
  }
): Promise<ApiResult<PageResult<AlertVO>>> {
  return get<PageResult<AlertVO>>('/api/alerts/my-tasks', params);
}

// 获取预警阈值配置
export function getAlertThreshold(): Promise<ApiResult<{ severityThreshold: number; enabled: boolean }>> {
  return get<{ severityThreshold: number; enabled: boolean }>('/api/alerts/threshold');
}

// 更新预警阈值配置
export function updateAlertThreshold(data: { severityThreshold?: number; enabled?: boolean }): Promise<ApiResult<void>> {
  return put<void>('/api/alerts/threshold', data);
}

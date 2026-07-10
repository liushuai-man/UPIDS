import { post, get } from '@/utils/request';
import type { ApiResult, MockGenerateVO, MockProgressVO } from '@/types/api';

// 生成管线数据
export function generatePipelineData(params?: {
  pipelineCount?: number;
}): Promise<ApiResult<MockGenerateVO>> {
  return post<MockGenerateVO>('/api/mock/pipeline', params);
}

// 生成缺陷数据
export function generateDefectData(params?: {
  inspectionCount?: number;
  defectRatio?: number;
}): Promise<ApiResult<MockGenerateVO>> {
  return post<MockGenerateVO>('/api/mock/defect', params);
}

// 生成全部模拟数据
export function generateAllData(params?: {
  pipelineCount?: number;
  inspectionCount?: number;
  defectRatio?: number;
}): Promise<ApiResult<MockGenerateVO>> {
  return post<MockGenerateVO>('/api/mock/generate', params);
}

// 兼容旧接口
export function generateMockData(params?: {
  pipelineCount?: number;
  inspectionCount?: number;
  defectRatio?: number;
  historyYears?: number;
}): Promise<ApiResult<MockGenerateVO>> {
  return generateAllData(params);
}

// 查询模拟数据生成进度
export function getMockProgress(
  jobId: string
): Promise<ApiResult<MockProgressVO>> {
  return get<MockProgressVO>(`/api/mock/generate/${jobId}`);
}

package com.upids.service;

import java.util.Map;

/**
 * Mock数据服务接口
 */
public interface MockService {

    /**
     * 生成管线数据
     * @param pipelineCount 管线数量
     */
    Map<String, Object> generatePipelineData(int pipelineCount);

    /**
     * 生成缺陷相关数据
     * @param inspectionCount 检测记录数量
     * @param defectRatio 缺陷比例 (0-1)
     */
    Map<String, Object> generateDefectData(int inspectionCount, double defectRatio);

    /**
     * 生成全部模拟数据
     * @param pipelineCount 管线数量
     * @param inspectionCount 检测记录数量
     * @param defectRatio 缺陷比例 (0-1)
     */
    Map<String, Object> generateAllData(int pipelineCount, int inspectionCount, double defectRatio);
}

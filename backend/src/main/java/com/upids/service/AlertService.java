package com.upids.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.upids.common.result.PageResult;
import com.upids.entity.AlertRecord;
import com.upids.entity.Defect;

/**
 * 预警服务接口
 */
public interface AlertService extends IService<AlertRecord> {

    /**
     * 创建预警（判断是否触发）
     */
    void createAlert(Defect defect);

    /**
     * 预警列表（分页，支持筛选）
     */
    PageResult<AlertRecord> listAlerts(Integer page, Integer pageSize, Boolean isRead,
                                        String alertType, String pipelineId, Integer minLevel,
                                        String startTime, String endTime, String status);

    /**
     * 未读预警数量
     */
    long getUnreadCount();

    /**
     * 标记单条已读
     */
    void markAsRead(Long alertId);

    /**
     * 全部已读
     */
    void markAllAsRead();

    /**
     * 派遣维修（管理员）
     */
    void dispatchRepair(Long alertId);

    /**
     * 完成维修（普通用户）
     */
    void completeRepair(Long alertId, Long userId);

    /**
     * 获取派遣给指定用户的任务
     */
    PageResult<AlertRecord> getTasksByUser(Long userId, Integer page, Integer pageSize, String status);

    /**
     * 获取当前预警阈值设置
     */
    java.util.Map<String, Object> getThresholdConfig();

    /**
     * 更新预警阈值设置
     */
    void updateThresholdConfig(Integer severityThreshold, Boolean enabled);
}

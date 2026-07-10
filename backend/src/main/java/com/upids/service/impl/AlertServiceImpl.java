package com.upids.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.upids.common.enums.AlertTypeEnum;
import com.upids.common.exception.BusinessException;
import com.upids.common.result.PageResult;
import com.upids.entity.AlertRecord;
import com.upids.entity.Defect;
import com.upids.entity.Pipeline;
import com.upids.entity.SysUser;
import com.upids.mapper.AlertRecordMapper;
import com.upids.mapper.DefectMapper;
import com.upids.mapper.PipelineMapper;
import com.upids.mapper.SysUserMapper;
import com.upids.service.AlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 预警服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertServiceImpl extends ServiceImpl<AlertRecordMapper, AlertRecord> implements AlertService {

    private final SysUserMapper sysUserMapper;
    private final DefectMapper defectMapper;
    private final PipelineMapper pipelineMapper;

    /** 运行时可变的预警阈值（初始值从配置读取，可通过API动态修改） */
    private volatile int severityThreshold = 1;
    private volatile boolean alertEnabled = true;

    @Value("${upids.alert.severity-threshold:1}")
    public void setInitialSeverityThreshold(Integer value) {
        this.severityThreshold = value;
    }

    @Value("${upids.alert.auto-dispatch-threshold:4}")
    private Integer autoDispatchThreshold;

    @Override
    public void createAlert(Defect defect) {
        if (!alertEnabled) {
            return;
        }
        if (defect.getSeverityLevel() == null || defect.getSeverityLevel() < severityThreshold) {
            return;
        }

        AlertRecord alert = new AlertRecord();
        alert.setDefectId(defect.getDefectId());
        alert.setPipelineId(defect.getPipelineId());
        alert.setAlertLevel(defect.getSeverityLevel());
        alert.setAlertType(AlertTypeEnum.THRESHOLD);
        alert.setAlertMessage(buildAlertMessage(defect));
        alert.setIsRead(false);
        alert.setTriggeredAt(LocalDateTime.now());
        alert.setCreatedAt(LocalDateTime.now());

        // 自动派遣逻辑：当严重等级 >= autoDispatchThreshold 时自动派遣
        if (defect.getSeverityLevel() >= autoDispatchThreshold) {
            SysUser assignee = findAvailableUser();
            if (assignee != null) {
                alert.setStatus("dispatched");
                alert.setAssignedTo(assignee.getId());
                alert.setDispatchedAt(LocalDateTime.now());
                alert.setIsRead(true);
                save(alert);
                log.info("Alert created and auto-dispatched to user {}: severity={}", assignee.getUsername(), defect.getSeverityLevel());
                return;
            }
        }

        alert.setStatus("pending");
        save(alert);
        log.info("Alert created for defect {}: severity={}", defect.getDefectId(), defect.getSeverityLevel());
    }

    /**
     * 查找可用的普通用户（轮询分配）
     */
    private SysUser findAvailableUser() {
        List<SysUser> users = sysUserMapper.selectList(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getRole, "user")
                        .eq(SysUser::getStatus, 1)
                        .orderByAsc(SysUser::getId)
        );
        if (users.isEmpty()) {
            return null;
        }
        // 简单轮询：分配给任务最少的用户
        SysUser bestUser = null;
        long minTasks = Long.MAX_VALUE;
        for (SysUser user : users) {
            long taskCount = count(new LambdaQueryWrapper<AlertRecord>()
                    .eq(AlertRecord::getAssignedTo, user.getId())
                    .ne(AlertRecord::getStatus, "completed"));
            if (taskCount < minTasks) {
                minTasks = taskCount;
                bestUser = user;
            }
        }
        return bestUser;
    }

    @Override
    public PageResult<AlertRecord> listAlerts(Integer page, Integer pageSize, Boolean isRead,
                                               String alertType, String pipelineId, Integer minLevel,
                                               String startTime, String endTime, String status) {
        LambdaQueryWrapper<AlertRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByDesc(AlertRecord::getTriggeredAt);

        if (isRead != null) {
            wrapper.eq(AlertRecord::getIsRead, isRead);
        }

        if (alertType != null && !alertType.isBlank()) {
            wrapper.eq(AlertRecord::getAlertType, AlertTypeEnum.valueOf(alertType.toUpperCase()));
        }

        if (pipelineId != null && !pipelineId.isBlank()) {
            wrapper.eq(AlertRecord::getPipelineId, pipelineId);
        }

        if (minLevel != null && minLevel > 0) {
            wrapper.ge(AlertRecord::getAlertLevel, minLevel);
        }

        if (startTime != null && !startTime.isBlank()) {
            wrapper.ge(AlertRecord::getTriggeredAt, startTime);
        }

        if (endTime != null && !endTime.isBlank()) {
            wrapper.le(AlertRecord::getTriggeredAt, endTime + " 23:59:59");
        }

        if (status != null && !status.isBlank()) {
            wrapper.eq(AlertRecord::getStatus, status);
        }

        Page<AlertRecord> pageResult = page(new Page<>(page, pageSize), wrapper);
        return PageResult.of(pageResult.getRecords(), pageResult.getTotal(), page, pageSize);
    }

    @Override
    public long getUnreadCount() {
        return count(new LambdaQueryWrapper<AlertRecord>()
                .eq(AlertRecord::getIsRead, false));
    }

    @Override
    public void markAsRead(Long alertId) {
        AlertRecord alert = getById(alertId);
        if (alert == null) {
            throw BusinessException.notFound("预警记录不存在: " + alertId);
        }
        alert.setIsRead(true);
        updateById(alert);
    }

    @Override
    public void markAllAsRead() {
        update(new LambdaUpdateWrapper<AlertRecord>()
                .eq(AlertRecord::getIsRead, false)
                .set(AlertRecord::getIsRead, true));
    }

    @Override
    public void dispatchRepair(Long alertId) {
        AlertRecord alert = getById(alertId);
        if (alert == null) {
            throw BusinessException.notFound("预警记录不存在: " + alertId);
        }
        SysUser assignee = findAvailableUser();
        if (assignee == null) {
            throw BusinessException.badRequest("没有可用的维修人员，请先创建普通用户");
        }
        alert.setStatus("dispatched");
        alert.setAssignedTo(assignee.getId());
        alert.setDispatchedAt(LocalDateTime.now());
        alert.setIsRead(true);
        updateById(alert);

        // 同步更新管线状态为维修中
        if (alert.getDefectId() != null) {
            try {
                Defect defect = defectMapper.selectById(alert.getDefectId());
                if (defect != null && defect.getPipelineId() != null) {
                    Pipeline pipeline = pipelineMapper.selectById(defect.getPipelineId());
                    if (pipeline != null) {
                        pipeline.setStatus(3); // 3=维修中
                        pipelineMapper.updateById(pipeline);
                        log.info("Pipeline {} status set to repairing", defect.getPipelineId());
                    }
                }
            } catch (Exception e) {
                log.error("Failed to update pipeline status on dispatch: {}", e.getMessage());
            }
        }

        log.info("Alert {} dispatched to user {} ({})", alertId, assignee.getId(), assignee.getUsername());
    }

    @Override
    public void completeRepair(Long alertId, Long userId) {
        AlertRecord alert = getById(alertId);
        if (alert == null) {
            throw BusinessException.notFound("预警记录不存在: " + alertId);
        }
        if (!"dispatched".equals(alert.getStatus())) {
            throw BusinessException.badRequest("预警状态不正确，无法完成");
        }
        // 校验操作者是否为被分配的用户
        if (userId != null && alert.getAssignedTo() != null && !userId.equals(alert.getAssignedTo())) {
            throw BusinessException.badRequest("只有被分配的维修人员才能完成此任务");
        }
        alert.setStatus("completed");
        alert.setCompletedAt(LocalDateTime.now());
        updateById(alert);

        // 同步标记关联缺陷为已修复
        if (alert.getDefectId() != null) {
            try {
                Defect defect = defectMapper.selectById(alert.getDefectId());
                if (defect != null) {
                    defect.setResolved(true);
                    defectMapper.updateById(defect);
                    log.info("Defect {} marked as resolved", alert.getDefectId());

                    // 同步更新管线状态为正常
                    if (defect.getPipelineId() != null) {
                        try {
                            Pipeline pipeline = pipelineMapper.selectById(defect.getPipelineId());
                            if (pipeline != null) {
                                pipeline.setStatus(1); // 1=正常
                                pipelineMapper.updateById(pipeline);
                                log.info("Pipeline {} status set to normal", defect.getPipelineId());
                            }
                        } catch (Exception e) {
                            log.error("Failed to update pipeline {} status: {}", defect.getPipelineId(), e.getMessage());
                        }
                    }
                }
            } catch (Exception e) {
                log.error("Failed to mark defect {} as resolved: {}", alert.getDefectId(), e.getMessage());
            }
        }

        log.info("Alert {} completed by user {}", alertId, userId);
    }

    @Override
    public PageResult<AlertRecord> getTasksByUser(Long userId, Integer page, Integer pageSize, String status) {
        LambdaQueryWrapper<AlertRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AlertRecord::getAssignedTo, userId);
        if (status != null && !status.isBlank()) {
            wrapper.eq(AlertRecord::getStatus, status);
        }
        wrapper.orderByDesc(AlertRecord::getDispatchedAt);
        Page<AlertRecord> pageResult = page(new Page<>(page, pageSize), wrapper);
        return PageResult.of(pageResult.getRecords(), pageResult.getTotal(), page, pageSize);
    }

    private String buildAlertMessage(Defect defect) {
        String typeDesc = defect.getDefectType() != null ? defect.getDefectType().getDescription() : "未知";
        return String.format("管线 %s 检测到 %s 缺陷，严重等级: %d，请及时处理",
                defect.getPipelineId(), typeDesc, defect.getSeverityLevel());
    }

    @Override
    public java.util.Map<String, Object> getThresholdConfig() {
        java.util.Map<String, Object> config = new java.util.HashMap<>();
        config.put("severityThreshold", severityThreshold);
        config.put("enabled", alertEnabled);
        return config;
    }

    @Override
    public void updateThresholdConfig(Integer newThreshold, Boolean enabled) {
        int oldThreshold = this.severityThreshold;
        boolean wasEnabled = this.alertEnabled;

        if (newThreshold != null && newThreshold >= 1 && newThreshold <= 5) {
            this.severityThreshold = newThreshold;
        }
        if (enabled != null) {
            this.alertEnabled = enabled;
        }
        log.info("Alert threshold config updated: severityThreshold={}, enabled={}", severityThreshold, alertEnabled);

        // 回扫补建预警：阈值降低 或 从禁用恢复为启用时，扫描已有缺陷补建缺失的预警
        boolean thresholdLowered = newThreshold != null && newThreshold < oldThreshold;
        boolean justEnabled = enabled != null && enabled && !wasEnabled;
        if (thresholdLowered || justEnabled) {
            backfillAlerts(this.severityThreshold);
        }
    }

    /**
     * 回扫已有缺陷，为满足阈值但没有预警记录的缺陷补建预警
     */
    private void backfillAlerts(int threshold) {
        try {
            // 查找严重等级 >= 阈值的所有缺陷
            List<Defect> defects = defectMapper.selectList(
                    new LambdaQueryWrapper<Defect>()
                            .ge(Defect::getSeverityLevel, threshold)
                            .orderByDesc(Defect::getDetectedAt)
            );

            if (defects.isEmpty()) {
                log.info("Backfill: no defects found with severity >= {}", threshold);
                return;
            }

            int created = 0;
            for (Defect defect : defects) {
                // 检查该缺陷是否已有预警记录
                Long existCount = count(new LambdaQueryWrapper<AlertRecord>()
                        .eq(AlertRecord::getDefectId, defect.getDefectId()));
                if (existCount > 0) {
                    continue;
                }
                try {
                    createAlert(defect);
                    created++;
                } catch (Exception e) {
                    log.warn("Backfill: failed to create alert for defect {}: {}", defect.getDefectId(), e.getMessage());
                }
            }
            log.info("Backfill completed: scanned {} defects, created {} new alerts", defects.size(), created);
        } catch (Exception e) {
            log.error("Backfill failed: {}", e.getMessage(), e);
        }
    }
}

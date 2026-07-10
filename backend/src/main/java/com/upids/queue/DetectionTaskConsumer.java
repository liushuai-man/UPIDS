package com.upids.queue;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.upids.client.PythonDetectClient;
import com.upids.common.enums.TaskStatusEnum;
import com.upids.entity.DetectionTask;
import com.upids.entity.Defect;
import com.upids.entity.Pipeline;
import com.upids.entity.InspectionRecord;
import com.upids.mapper.DefectMapper;
import com.upids.mapper.DetectionTaskMapper;
import com.upids.mapper.InspectionRecordMapper;
import com.upids.mapper.PipelineMapper;
import com.upids.service.AlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * 识别任务队列消费者
 * 使用 BlockingQueue 实现
 * 消费 pending 任务 → 改为 running → 调用 Python → 改为 done/failed
 * 失败最多重试 3 次
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DetectionTaskConsumer {

    private final DetectionTaskMapper detectionTaskMapper;
    private final InspectionRecordMapper inspectionRecordMapper;
    private final DefectMapper defectMapper;
    private final PipelineMapper pipelineMapper;
    private final PythonDetectClient pythonDetectClient;
    private final AlertService alertService;

    @Lazy
    @org.springframework.beans.factory.annotation.Autowired
    private DetectionTaskConsumer self;

    @Qualifier("taskExecutor")
    @org.springframework.beans.factory.annotation.Autowired
    private Executor taskExecutor;

    private final BlockingQueue<Long> taskQueue = new LinkedBlockingQueue<>(1000);

    /** 正在处理中的任务ID集合，防止并发重复处理 */
    private final Set<Long> processingTasks = ConcurrentHashMap.newKeySet();

    private static final int MAX_RETRY_COUNT = 3;
    private static final long STUCK_TIMEOUT_MINUTES = 5;
    private static final double MIN_CONFIDENCE_THRESHOLD = 0.5;

    /**
     * 启动时异步恢复所有卡在 RUNNING 状态的任务
     * 避免因服务重启导致任务永远卡在"识别中"
     */
    @PostConstruct
    public void recoverOnStartup() {
        try {
            // 异步执行，不阻塞 Spring 启动
            taskExecutor.execute(() -> {
                try {
                    Thread.sleep(3000); // 等待数据源完全就绪
                    List<DetectionTask> runningTasks = detectionTaskMapper.selectList(
                            new LambdaQueryWrapper<DetectionTask>()
                                    .eq(DetectionTask::getStatus, TaskStatusEnum.RUNNING)
                    );
                    if (!runningTasks.isEmpty()) {
                        log.warn("Found {} RUNNING tasks on startup, recovering to PENDING", runningTasks.size());
                        for (DetectionTask task : runningTasks) {
                            UpdateWrapper<DetectionTask> uw = new UpdateWrapper<>();
                            uw.eq("task_id", task.getTaskId());
                            uw.set("status", TaskStatusEnum.PENDING.getValue());
                            uw.set("error_message", null);
                            detectionTaskMapper.update(null, uw);
                            enqueue(task.getTaskId());
                        }
                    }
                } catch (Exception e) {
                    log.error("Failed to recover tasks on startup", e);
                }
            });
        } catch (Exception e) {
            log.error("Failed to submit startup recovery task", e);
        }
    }

    /**
     * 添加任务到队列
     */
    public void enqueue(Long taskId) {
        try {
            taskQueue.put(taskId);
            log.info("Task {} enqueued", taskId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Failed to enqueue task {}", taskId, e);
        }
    }

    /**
     * 每 3 秒检查并消费待处理任务
     * 优先从内存队列取，同时从数据库兜底查询
     */
    @Scheduled(fixedDelay = 1000)
    public void consumeTasks() {
        // 先回收卡住的 running 任务
        recoverStuckTasks();

        // 从内存队列取任务
        int count = 0;
        while (!taskQueue.isEmpty() && count < 10) {
            Long taskId = taskQueue.poll();
            if (taskId != null && processingTasks.add(taskId)) {
                final Long tid = taskId;
                taskExecutor.execute(() -> {
                    try {
                        processTask(tid);
                    } finally {
                        processingTasks.remove(tid);
                    }
                });
                count++;
            }
        }

        // 兜底：从数据库查询未入队的 pending 任务
        if (count == 0) {
            List<DetectionTask> pendingTasks = detectionTaskMapper.selectList(
                    new LambdaQueryWrapper<DetectionTask>()
                            .eq(DetectionTask::getStatus, TaskStatusEnum.PENDING)
                            .orderByAsc(DetectionTask::getCreatedAt)
                            .last("LIMIT 10")
            );
            for (DetectionTask t : pendingTasks) {
                if (!taskQueue.contains(t.getTaskId()) && processingTasks.add(t.getTaskId())) {
                    final Long tid = t.getTaskId();
                    taskExecutor.execute(() -> {
                        try {
                            processTask(tid);
                        } finally {
                            processingTasks.remove(tid);
                        }
                    });
                }
            }
        }
    }

    /**
     * 回收卡住的 running 任务（超过2分钟未完成的）
     */
    private void recoverStuckTasks() {
        try {
            List<DetectionTask> stuckTasks = detectionTaskMapper.selectList(
                    new LambdaQueryWrapper<DetectionTask>()
                            .eq(DetectionTask::getStatus, TaskStatusEnum.RUNNING)
                            .lt(DetectionTask::getStartedAt, LocalDateTime.now().minusMinutes(STUCK_TIMEOUT_MINUTES))
            );
            for (DetectionTask stuck : stuckTasks) {
                // 跳过正在处理中的任务（防止竞态条件）
                if (processingTasks.contains(stuck.getTaskId())) {
                    log.debug("Skipping stuck recovery for task {} - currently being processed", stuck.getTaskId());
                    continue;
                }
                log.warn("Recovering stuck task {}, started at {}", stuck.getTaskId(), stuck.getStartedAt());
                // 使用 UpdateWrapper + 枚举 value 直接写入
                UpdateWrapper<DetectionTask> uw = new UpdateWrapper<>();
                uw.eq("task_id", stuck.getTaskId());
                uw.set("status", TaskStatusEnum.PENDING.getValue());
                uw.set("error_message", null);
                detectionTaskMapper.update(null, uw);
                enqueue(stuck.getTaskId());
            }
        } catch (Exception e) {
            log.error("Failed to recover stuck tasks", e);
        }
    }

    /**
     * 处理单个任务
     * pending → running → 调用Python → done/failed
     * 失败最多重试3次
     */
    public void processTask(Long taskId) {
        DetectionTask task = detectionTaskMapper.selectById(taskId);
        if (task == null) {
            log.warn("Task {} not found", taskId);
            return;
        }

        // 只处理 pending 状态的任务
        if (task.getStatus() != TaskStatusEnum.PENDING) {
            log.debug("Task {} status is {}, skip", taskId, task.getStatus());
            return;
        }

        log.info("=== Task {} start processing ===", taskId);

        // 先检查 Python 服务是否可用，不可用直接标记失败，不浪费重试次数
        if (!pythonDetectClient.healthCheck()) {
            updateTaskStatus(taskId, TaskStatusEnum.FAILED, "Python识别服务未启动，请先启动 python-service",
                    null, null, null, null);
            log.warn("Task {} failed: Python service unavailable", taskId);
            return;
        }

        // 更新状态为 running
        updateTaskStatus(taskId, TaskStatusEnum.RUNNING, null, null, null, null, null);
        log.info("Task {} status -> RUNNING", taskId);

        InspectionRecord record = null;
        TaskStatusEnum finalStatus = TaskStatusEnum.FAILED;
        String finalError = null;
        String detectionResult = null;
        BigDecimal confidenceScore = null;
        LocalDateTime finishedAt = null;
        Integer retryCount = null;
        try {
            // 获取关联的检测记录
            record = inspectionRecordMapper.selectById(task.getRecordId());
            if (record == null) {
                throw new RuntimeException("检测记录不存在: " + task.getRecordId());
            }

            // 调用 Python 识别服务
            String imagePath = record.getImagePath();
            log.info("Task {} calling Python detect, imagePath={}", taskId, imagePath);
            PythonDetectClient.DetectResponse response = pythonDetectClient.detect(
                    imagePath, record.getPipelineId(), task.getRecordId());

            // 解析结果，保存缺陷
            if (response != null && response.isSuccess()) {
                detectionResult = response.getDefectType();
                confidenceScore = response.getConfidenceScore() != null 
                    ? response.getConfidenceScore() 
                    : BigDecimal.valueOf(response.getConfidence() != null ? response.getConfidence() : 0);
                
                if (response.getDefectType() != null && !"none".equalsIgnoreCase(response.getDefectType())) {
                    // 置信度过滤：低于阈值的结果视为无缺陷
                    if (confidenceScore.doubleValue() >= MIN_CONFIDENCE_THRESHOLD) {
                        saveDefect(record, response);
                    } else {
                        log.info("Task {} confidence {} below threshold {}, treating as none",
                                taskId, confidenceScore, MIN_CONFIDENCE_THRESHOLD);
                        detectionResult = "none";
                    }
                }
            } else {
                detectionResult = "none";
                confidenceScore = BigDecimal.ZERO;
            }

            // 标记任务完成
            finalStatus = TaskStatusEnum.DONE;
            finalError = null;
            finishedAt = LocalDateTime.now();
            log.info("Task {} processing succeeded, detectionResult={}", taskId, detectionResult);

        } catch (Exception e) {
            log.error("Task {} processing failed", taskId, e);

            int currentRetry = task.getRetryCount() == null ? 0 : task.getRetryCount();
            if (currentRetry < MAX_RETRY_COUNT) {
                finalStatus = TaskStatusEnum.PENDING;
                retryCount = currentRetry + 1;
                finalError = e.getMessage();
                // 重新入队
                enqueue(taskId);
            } else {
                finalStatus = TaskStatusEnum.FAILED;
                finalError = e.getMessage();
                finishedAt = LocalDateTime.now();
            }
        }

        // 最终更新任务状态（使用 UpdateWrapper + 枚举 value 直接写入，确保状态一定被持久化）
        try {
            updateTaskStatus(taskId, finalStatus, finalError, detectionResult, confidenceScore, finishedAt, retryCount);
            log.info("Task {} final status updated to: {}", taskId, finalStatus.getValue());
        } catch (Exception e) {
            log.error("Task {} CRITICAL: failed to update final status to {}", taskId, finalStatus.getValue(), e);
            // 最后一次尝试：只更新状态字段
            try {
                UpdateWrapper<DetectionTask> emergencyUpdate = new UpdateWrapper<>();
                emergencyUpdate.eq("task_id", taskId);
                emergencyUpdate.set("status", finalStatus.getValue());
                detectionTaskMapper.update(null, emergencyUpdate);
                log.info("Task {} emergency status update succeeded", taskId);
            } catch (Exception e2) {
                log.error("Task {} EMERGENCY UPDATE ALSO FAILED", taskId, e2);
            }
        }

        // 同步检测结果到巡检记录（独立 try-catch，不影响任务状态）
        if (record != null && finalStatus == TaskStatusEnum.DONE) {
            try {
                InspectionRecord syncRecord = new InspectionRecord();
                syncRecord.setRecordId(record.getRecordId());
                syncRecord.setDetectionResult(detectionResult);
                syncRecord.setConfidenceScore(confidenceScore);
                inspectionRecordMapper.updateById(syncRecord);
            } catch (Exception e) {
                log.error("Task {} sync inspection record failed, but task marked as done", taskId, e);
            }
        }
    }

    /**
     * 使用 UpdateWrapper 更新任务状态（直接用枚举 value 字符串写入，绕过 @EnumValue 可能的序列化问题）
     */
    private void updateTaskStatus(Long taskId, TaskStatusEnum status, String errorMessage,
                                   String detectionResult, BigDecimal confidenceScore,
                                   LocalDateTime finishedAt, Integer retryCount) {
        UpdateWrapper<DetectionTask> wrapper = new UpdateWrapper<>();
        wrapper.eq("task_id", taskId);
        wrapper.set("status", status.getValue());
        wrapper.set("error_message", errorMessage);
        if (detectionResult != null) {
            wrapper.set("detection_result", detectionResult);
        }
        if (confidenceScore != null) {
            wrapper.set("confidence_score", confidenceScore);
        }
        if (finishedAt != null) {
            wrapper.set("finished_at", finishedAt);
        }
        if (retryCount != null) {
            wrapper.set("retry_count", retryCount);
        }
        if (TaskStatusEnum.RUNNING.equals(status)) {
            wrapper.set("started_at", LocalDateTime.now());
        }
        int rows = detectionTaskMapper.update(null, wrapper);
        log.debug("Task {} updateTaskStatus: status={}, rows={}", taskId, status.getValue(), rows);
    }

    /**
     * 保存缺陷记录并触发预警（带去重检查，防止重试时重复保存）
     */
    private void saveDefect(InspectionRecord record, PythonDetectClient.DetectResponse response) {
        // 去重检查：如果该记录已有同类型缺陷，跳过保存
        Long existingCount = defectMapper.selectCount(
                new LambdaQueryWrapper<Defect>()
                        .eq(Defect::getRecordId, record.getRecordId())
                        .eq(Defect::getSource, response.getSource() != null ? response.getSource() : "ai")
        );
        if (existingCount > 0) {
            log.info("Defect already exists for record {}, skipping save", record.getRecordId());
            return;
        }

        Defect defect = new Defect();
        defect.setRecordId(record.getRecordId());
        defect.setPipelineId(record.getPipelineId());

        if (response.getDefectType() != null) {
            try {
                defect.setDefectType(com.upids.common.enums.DefectTypeEnum.fromValue(response.getDefectType()));
            } catch (IllegalArgumentException e) {
                defect.setDefectType(com.upids.common.enums.DefectTypeEnum.CRACK);
            }
        }

        defect.setSeverityLevel(response.getSeverityLevel() != null ? response.getSeverityLevel() : 1);
        defect.setConfidenceScore(response.getConfidenceScore() != null
                ? response.getConfidenceScore() : BigDecimal.valueOf(response.getConfidence() != null ? response.getConfidence() : 0));
        defect.setBbox(response.getBbox());
        defect.setSource(response.getSource() != null ? response.getSource() : "ai");

        // 设置缺陷位置：优先使用Python返回的坐标，否则从管线几何获取
        String locationWkt = null;
        if (response.getLocation() != null) {
            Object lngObj = response.getLocation().get("lng");
            Object latObj = response.getLocation().get("lat");
            if (lngObj != null && latObj != null) {
                double lng = ((Number) lngObj).doubleValue();
                double lat = ((Number) latObj).doubleValue();
                if (lng != 0 || lat != 0) {
                    locationWkt = String.format("POINT(%f %f)", lng, lat);
                }
            }
        }
        if (locationWkt == null && record.getPipelineId() != null) {
            try {
                locationWkt = pipelineMapper.getPipelineStartPointWKT(record.getPipelineId());
            } catch (Exception e) {
                log.warn("Failed to get pipeline start point for pipeline {}: {}", record.getPipelineId(), e.getMessage());
            }
        }
        if (locationWkt != null && !locationWkt.isEmpty()) {
            defect.setLocation(locationWkt);
        }

        defect.setResolved(false);
        defect.setDetectedAt(LocalDateTime.now());
        defect.setCreatedAt(LocalDateTime.now());
        defectMapper.insert(defect);

        // 同步更新管线状态为异常
        if (defect.getPipelineId() != null) {
            try {
                Pipeline pipeline = pipelineMapper.selectById(defect.getPipelineId());
                if (pipeline != null && pipeline.getStatus() != null && pipeline.getStatus() < 2) {
                    pipeline.setStatus(2); // 2=异常
                    pipelineMapper.updateById(pipeline);
                    log.info("Pipeline {} status set to anomaly due to defect {}", defect.getPipelineId(), defect.getDefectId());
                }
            } catch (Exception e) {
                log.error("Failed to update pipeline {} status: {}", defect.getPipelineId(), e.getMessage());
            }
        }

        // 触发预警判断（独立 try-catch，预警失败不影响缺陷保存和任务状态）
        try {
            alertService.createAlert(defect);
        } catch (Exception e) {
            log.error("Failed to create alert for defect {}: {}", defect.getDefectId(), e.getMessage(), e);
        }

        log.info("Defect saved: defectId={}, pipelineId={}", defect.getDefectId(), defect.getPipelineId());
    }

    /**
     * 获取待处理任务数量
     */
    public int getPendingTaskCount() {
        return detectionTaskMapper.selectCount(
                new LambdaQueryWrapper<DetectionTask>()
                        .eq(DetectionTask::getStatus, TaskStatusEnum.PENDING)
        ).intValue();
    }

    /**
     * 获取队列大小
     */
    public int getQueueSize() {
        return taskQueue.size();
    }

    /**
     * 异步处理任务（用于重试或手动触发）
     */
    @Async("taskExecutor")
    public void processTaskAsync(Long taskId) {
        if (!processingTasks.add(taskId)) {
            log.warn("Task {} is already being processed, skipping", taskId);
            return;
        }
        try {
            processTask(taskId);
        } finally {
            processingTasks.remove(taskId);
        }
    }
}

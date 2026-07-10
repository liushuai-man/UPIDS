package com.upids.controller;

import com.upids.common.result.PageResult;
import com.upids.common.result.Result;
import com.upids.entity.AlertRecord;
import com.upids.service.AlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 预警控制器
 */
@Tag(name = "预警管理", description = "预警记录管理接口")
@Slf4j
@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertService alertService;

    @Operation(summary = "预警列表")
    @GetMapping
    public Result<PageResult<AlertRecord>> listAlerts(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) String alertType,
            @RequestParam(required = false) String pipelineId,
            @RequestParam(required = false) Integer minLevel,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestParam(required = false) String status) {
        return Result.success(alertService.listAlerts(page, pageSize, isRead, alertType, pipelineId, minLevel, startTime, endTime, status));
    }

    @Operation(summary = "未读预警数量")
    @GetMapping("/unread-count")
    public Result<Map<String, Long>> getUnreadCount() {
        Map<String, Long> data = new HashMap<>();
        data.put("count", alertService.getUnreadCount());
        return Result.success(data);
    }

    @Operation(summary = "标记单条已读")
    @PutMapping("/{id}/read")
    public Result<Void> markAsRead(@PathVariable Long id) {
        alertService.markAsRead(id);
        return Result.success();
    }

    @Operation(summary = "全部已读")
    @PutMapping("/read-all")
    public Result<Void> markAllAsRead() {
        alertService.markAllAsRead();
        return Result.success();
    }

    @Operation(summary = "派遣维修（管理员）")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}/dispatch")
    public Result<Void> dispatchRepair(@PathVariable Long id) {
        alertService.dispatchRepair(id);
        return Result.success();
    }

    @Operation(summary = "完成维修（普通用户）")
    @PutMapping("/{id}/complete")
    public Result<Void> completeRepair(@PathVariable Long id) {
        Long userId = getCurrentUserId();
        alertService.completeRepair(id, userId);
        return Result.success();
    }

    @Operation(summary = "获取派遣给当前用户的预警")
    @GetMapping("/my-tasks")
    public Result<PageResult<AlertRecord>> getMyTasks(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(required = false) String status) {
        Long userId = getCurrentUserId();
        log.info("getMyTasks called: userId={}, page={}, pageSize={}, status={}", userId, page, pageSize, status);
        PageResult<AlertRecord> result = alertService.getTasksByUser(userId, page, pageSize, status);
        log.info("getMyTasks result: total={}, listSize={}", result.getTotal(), result.getList().size());
        return Result.success(result);
    }

    @Operation(summary = "获取预警阈值配置")
    @GetMapping("/threshold")
    public Result<Map<String, Object>> getThresholdConfig() {
        return Result.success(alertService.getThresholdConfig());
    }

    @Operation(summary = "更新预警阈值配置")
    @PutMapping("/threshold")
    public Result<Void> updateThresholdConfig(@RequestBody Map<String, Object> body) {
        Integer severityThreshold = body.get("severityThreshold") != null
                ? ((Number) body.get("severityThreshold")).intValue() : null;
        Boolean enabled = body.get("enabled") != null
                ? (Boolean) body.get("enabled") : null;
        alertService.updateThresholdConfig(severityThreshold, enabled);
        return Result.success();
    }

    private Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Long) {
            return (Long) authentication.getPrincipal();
        }
        log.warn("getCurrentUserId failed: auth={}, principal={}, principalType={}",
                authentication != null,
                authentication != null ? authentication.getPrincipal() : null,
                authentication != null && authentication.getPrincipal() != null ? authentication.getPrincipal().getClass().getName() : "null");
        return null;
    }
}

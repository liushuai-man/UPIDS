-- ============================================
-- 按真实业务链路重建预警数据
-- 链路: inspection_record → detection_task → defect → alert_record
-- 执行方式: docker exec -it upids-postgres psql -U upids_admin -d upids -f /docker-entrypoint-initdb.d/seed_real_flow.sql
-- ============================================

-- 0. 确保表结构完整
ALTER TABLE defect ADD COLUMN IF NOT EXISTS resolved BOOLEAN DEFAULT FALSE;
ALTER TABLE alert_record 
ADD COLUMN IF NOT EXISTS status VARCHAR(20) DEFAULT 'pending',
ADD COLUMN IF NOT EXISTS assigned_to BIGINT,
ADD COLUMN IF NOT EXISTS dispatched_at TIMESTAMP,
ADD COLUMN IF NOT EXISTS completed_at TIMESTAMP;

-- 1. 清除旧的预警和缺陷数据（保留巡检记录和检测任务）
DELETE FROM alert_record;
DELETE FROM defect;

-- 2. 确保有足够的巡检记录（至少 15 条）
INSERT INTO inspection_record (pipeline_id, user_id, image_path, image_name, created_at)
SELECT 
    p.pipeline_id,
    (SELECT id FROM sys_user WHERE role = 'user' LIMIT 1),
    '/uploads/inspection/' || p.pipeline_id || '_' || gs || '.jpg',
    p.pipeline_id || '_' || gs || '.jpg',
    CURRENT_TIMESTAMP - ((gs * 2 + p_row) || ' days')::INTERVAL
FROM pipeline p
CROSS JOIN generate_series(1, 2) AS gs
LEFT JOIN inspection_record ir ON ir.pipeline_id = p.pipeline_id
WHERE ir.record_id IS NULL
LIMIT 15;

-- 3. 为新巡检记录创建检测任务（状态为 done，模拟已完成的识别）
INSERT INTO detection_task (record_id, status, detection_result, confidence_score, started_at, finished_at, created_at)
SELECT 
    ir.record_id,
    'done',
    CASE (ir.record_id % 5)
        WHEN 0 THEN 'crack'
        WHEN 1 THEN 'corrosion'
        WHEN 2 THEN 'fracture'
        WHEN 3 THEN 'deformation'
        WHEN 4 THEN 'crack'
    END,
    (random() * 0.25 + 0.75)::DECIMAL(5,4),
    ir.created_at + INTERVAL '30 seconds',
    ir.created_at + INTERVAL '2 minutes',
    ir.created_at
FROM inspection_record ir
WHERE NOT EXISTS (
    SELECT 1 FROM detection_task dt WHERE dt.record_id = ir.record_id
);

-- 4. 按真实业务链路创建缺陷
-- 只为有检测任务且任务状态为 done 的巡检记录创建缺陷
-- source='ai'（与 DetectionTaskConsumer.saveDefect 一致）
-- 部分记录创建多个缺陷（模拟多次检测），部分不创建（模拟无缺陷）
INSERT INTO defect (record_id, pipeline_id, defect_type, severity_level, confidence_score, source, bbox, location, resolved, detected_at, created_at)
SELECT 
    dt.record_id,
    ir.pipeline_id,
    dt.detection_result::VARCHAR,
    CASE 
        WHEN dt.detection_result = 'fracture' THEN 5
        WHEN dt.detection_result = 'crack' AND random() > 0.4 THEN 4
        WHEN dt.detection_result = 'corrosion' AND random() > 0.5 THEN 4
        WHEN dt.detection_result = 'deformation' THEN 3
        ELSE 2
    END AS severity_level,
    dt.confidence_score,
    'ai',
    '{"x": ' || (random()*400+50)::int || ', "y": ' || (random()*400+50)::int || ', "width": 50, "height": 50}',
    ST_SetSRID(ST_MakePoint(
        116.4 + (random() * 0.2 - 0.1),
        39.9 + (random() * 0.2 - 0.1)
    ), 4326),
    false,
    dt.finished_at,
    dt.finished_at
FROM detection_task dt
JOIN inspection_record ir ON dt.record_id = ir.record_id
WHERE dt.status = 'done' 
  AND dt.detection_result != 'none'
  AND dt.confidence_score >= 0.5
  AND NOT EXISTS (SELECT 1 FROM defect d WHERE d.record_id = dt.record_id AND d.source = 'ai');

-- 5. 按真实业务链路创建预警
-- 模拟 AlertServiceImpl.createAlert 逻辑：
--   - severity >= 阈值（默认1）才创建预警
--   - severity >= 4 自动派遣给普通用户
INSERT INTO alert_record (defect_id, pipeline_id, alert_type, alert_level, alert_message, is_read, status, assigned_to, dispatched_at, triggered_at, created_at)
SELECT 
    d.defect_id,
    d.pipeline_id,
    'threshold'::VARCHAR,
    d.severity_level,
    FORMAT('管线 %s 检测到 %s 缺陷，严重等级: %s，请及时处理', 
           d.pipeline_id, d.defect_type, d.severity_level),
    CASE WHEN d.severity_level >= 4 THEN true ELSE false END,
    CASE WHEN d.severity_level >= 4 THEN 'dispatched' ELSE 'pending' END,
    CASE WHEN d.severity_level >= 4 THEN (SELECT id FROM sys_user WHERE role = 'user' ORDER BY id LIMIT 1) ELSE NULL END,
    CASE WHEN d.severity_level >= 4 THEN d.detected_at + INTERVAL '5 minutes' ELSE NULL END,
    d.detected_at,
    d.detected_at
FROM defect d
WHERE d.source = 'ai'
  AND d.severity_level >= 1
  AND NOT EXISTS (SELECT 1 FROM alert_record a WHERE a.defect_id = d.defect_id);

-- 6. 更新 detection_task 的 detection_result 与实际缺陷类型一致
UPDATE detection_task dt
SET detection_result = (
    SELECT d.defect_type FROM defect d 
    WHERE d.record_id = dt.record_id AND d.source = 'ai' 
    ORDER BY d.severity_level DESC LIMIT 1
)
WHERE dt.status = 'done' 
  AND EXISTS (SELECT 1 FROM defect d WHERE d.record_id = dt.record_id AND d.source = 'ai');

-- 7. 同步巡检记录的检测结果
UPDATE inspection_record ir
SET 
    detection_result = dt.detection_result,
    confidence_score = dt.confidence_score
FROM detection_task dt
WHERE ir.record_id = dt.record_id 
  AND dt.status = 'done'
  AND ir.detection_result IS NULL;

-- 8. 验证完整链路
SELECT '=== 完整业务链路验证 ===' AS info;

SELECT '巡检记录' AS 环节, COUNT(*) AS 数量 FROM inspection_record
UNION ALL
SELECT '检测任务(已完成)', COUNT(*) FROM detection_task WHERE status = 'done'
UNION ALL
SELECT '缺陷(AI检测)', COUNT(*) FROM defect WHERE source = 'ai'
UNION ALL
SELECT '预警记录', COUNT(*) FROM alert_record
UNION ALL
SELECT '  其中-待处理', COUNT(*) FROM alert_record WHERE status = 'pending'
UNION ALL
SELECT '  其中-已派遣', COUNT(*) FROM alert_record WHERE status = 'dispatched'
UNION ALL
SELECT '  其中-未读', COUNT(*) FROM alert_record WHERE is_read = false;

-- 显示预警详情
SELECT 
    a.alert_id,
    a.pipeline_id AS 管线,
    d.defect_type AS 缺陷类型,
    a.alert_level AS 等级,
    a.status AS 状态,
    a.is_read AS 已读,
    u.username AS 派遣给
FROM alert_record a
JOIN defect d ON a.defect_id = d.defect_id
LEFT JOIN sys_user u ON a.assigned_to = u.id
ORDER BY a.alert_level DESC, a.alert_id;

SELECT '=== 数据重建完成 ===' AS info;

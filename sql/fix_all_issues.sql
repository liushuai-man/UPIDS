-- ============================================
-- UPIDS 数据库修复脚本
-- 执行方式: psql -U upids_admin -d upids -f fix_all_issues.sql
-- ============================================

-- 1. 添加检测结果字段到detection_task表
ALTER TABLE detection_task 
ADD COLUMN IF NOT EXISTS detection_result VARCHAR(50),
ADD COLUMN IF NOT EXISTS confidence_score DECIMAL(5,4);

-- 2. 更新现有任务的检测结果（从inspection_record获取）
UPDATE detection_task dt
SET 
    detection_result = COALESCE(
        (SELECT ir.detection_result FROM inspection_record ir WHERE ir.record_id = dt.record_id),
        'none'
    ),
    confidence_score = COALESCE(
        (SELECT ir.confidence_score FROM inspection_record ir WHERE ir.record_id = dt.record_id),
        0
    )
WHERE dt.detection_result IS NULL;

-- 3. 确保pipeline表有足够的数据（检查并插入测试数据）
INSERT INTO pipeline (pipeline_id, pipeline_name, material_type, diameter, region_code, install_time, status, created_at)
SELECT 
    'PL-' || LPAD(generate_series::TEXT, 5, '0'),
    '管线-' || generate_series,
    CASE (generate_series % 4)
        WHEN 0 THEN '钢管'
        WHEN 1 THEN 'PE'
        WHEN 2 THEN 'PVC'
        WHEN 3 THEN '铸铁'
    END,
    (random() * 1000 + 100)::DECIMAL(10,2),
    CASE (generate_series % 8)
        WHEN 0 THEN 'BJ001'
        WHEN 1 THEN 'BJ002'
        WHEN 2 THEN 'SH001'
        WHEN 3 THEN 'SH002'
        WHEN 4 THEN 'GZ001'
        WHEN 5 THEN 'SZ001'
        WHEN 6 THEN 'CD001'
        WHEN 7 THEN 'WH001'
    END,
    CURRENT_TIMESTAMP - (random() * 365 * 3 || ' days')::INTERVAL,
    1,
    CURRENT_TIMESTAMP
FROM generate_series(1, 100)
ON CONFLICT (pipeline_id) DO NOTHING;

-- 4. 为现有管线添加空间坐标（模拟数据）
UPDATE pipeline 
SET geo_coordinates = ST_SetSRID(ST_MakePoint(
    116.4 + (random() * 0.2 - 0.1),
    39.9 + (random() * 0.2 - 0.1)
), 4326)
WHERE geo_coordinates IS NULL;

-- 5. 插入测试缺陷数据（severity_level >= 4 触发预警）
INSERT INTO defect (record_id, pipeline_id, defect_type, severity_level, confidence_score, source, bbox, detected_at, created_at)
SELECT 
    ir.record_id,
    ir.pipeline_id,
    CASE (ROW_NUMBER() OVER () % 4)
        WHEN 0 THEN 'crack'
        WHEN 1 THEN 'corrosion'
        WHEN 2 THEN 'fracture'
        WHEN 3 THEN 'deformation'
    END,
    CASE 
        WHEN ROW_NUMBER() OVER () <= 5 THEN 5  -- 高风险
        WHEN ROW_NUMBER() OVER () <= 10 THEN 4 -- 中高风险
        ELSE 3                                   -- 中等风险
    END,
    (random() * 0.3 + 0.7)::DECIMAL(5,4),
    'ai',
    '{"x": 100, "y": 100, "width": 50, "height": 50}',
    CURRENT_TIMESTAMP - (random() * 30 || ' days')::INTERVAL,
    CURRENT_TIMESTAMP
FROM inspection_record ir
WHERE NOT EXISTS (SELECT 1 FROM defect d WHERE d.record_id = ir.record_id)
LIMIT 20;

-- 5b. 确保 alert_record 表有派遣维修相关字段
ALTER TABLE alert_record 
ADD COLUMN IF NOT EXISTS status VARCHAR(20) DEFAULT 'pending',
ADD COLUMN IF NOT EXISTS assigned_to BIGINT,
ADD COLUMN IF NOT EXISTS dispatched_at TIMESTAMP,
ADD COLUMN IF NOT EXISTS completed_at TIMESTAMP;

-- 6. 插入预警记录（为高风险缺陷）
INSERT INTO alert_record (defect_id, pipeline_id, alert_type, alert_level, alert_message, is_read, status, triggered_at, created_at)
SELECT 
    d.defect_id,
    d.pipeline_id,
    'threshold',
    d.severity_level,
    FORMAT('管线 %s 检测到 %s 缺陷，严重等级: %s，请及时处理', 
           d.pipeline_id, d.defect_type, d.severity_level),
    false,
    'pending',
    d.detected_at,
    CURRENT_TIMESTAMP
FROM defect d
WHERE d.severity_level >= 4
AND NOT EXISTS (SELECT 1 FROM alert_record a WHERE a.defect_id = d.defect_id);

-- 7. 验证数据
SELECT '管线数量' as metric, COUNT(*) as count FROM pipeline
UNION ALL
SELECT '缺陷数量', COUNT(*) FROM defect
UNION ALL
SELECT '预警数量', COUNT(*) FROM alert_record
UNION ALL
SELECT '任务数量', COUNT(*) FROM detection_task;

-- 完成
SELECT '数据库修复完成！' as status;

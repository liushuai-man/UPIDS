-- 添加检测结果和置信度字段到detection_task表
ALTER TABLE detection_task 
ADD COLUMN IF NOT EXISTS detection_result VARCHAR(50),
ADD COLUMN IF NOT EXISTS confidence_score DECIMAL(5,4);

-- 更新现有任务的检测结果（如果有相关的巡检记录）
UPDATE detection_task dt
SET 
    detection_result = COALESCE(
        (SELECT dr.detection_result FROM inspection_record dr WHERE dr.record_id = dt.record_id),
        'none'
    ),
    confidence_score = COALESCE(
        (SELECT dr.confidence_score FROM inspection_record dr WHERE dr.record_id = dt.record_id),
        0
    )
WHERE dt.detection_result IS NULL;

-- 预警记录表添加派遣维修相关字段
ALTER TABLE alert_record 
ADD COLUMN IF NOT EXISTS status VARCHAR(20) DEFAULT 'pending',
ADD COLUMN IF NOT EXISTS assigned_to BIGINT,
ADD COLUMN IF NOT EXISTS dispatched_at TIMESTAMP,
ADD COLUMN IF NOT EXISTS completed_at TIMESTAMP;

-- 更新现有记录状态
UPDATE alert_record SET status = 'pending' WHERE status IS NULL;

-- 将已派遣的预警分配给普通用户（假设user用户ID为2）
UPDATE alert_record 
SET status = 'dispatched', 
    assigned_to = (SELECT id FROM sys_user WHERE username = 'user' LIMIT 1),
    dispatched_at = NOW()
WHERE status = 'pending' AND alert_level >= 4;

-- 添加索引
CREATE INDEX IF NOT EXISTS idx_alert_record_status ON alert_record(status);
CREATE INDEX IF NOT EXISTS idx_alert_record_assigned_to ON alert_record(assigned_to);

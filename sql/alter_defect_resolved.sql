-- 给 defect 表添加 resolved 字段，标记缺陷是否已修复
ALTER TABLE defect ADD COLUMN IF NOT EXISTS resolved BOOLEAN DEFAULT FALSE;

-- 更新已有数据的默认值
UPDATE defect SET resolved = FALSE WHERE resolved IS NULL;

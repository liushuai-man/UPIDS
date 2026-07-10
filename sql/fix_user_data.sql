-- 修复用户数据（确保UTF-8编码）
UPDATE sys_user SET real_name = '系统管理员' WHERE username = 'admin';
UPDATE sys_user SET real_name = '普通用户' WHERE username = 'user';

-- 验证修复结果
SELECT username, real_name FROM sys_user;

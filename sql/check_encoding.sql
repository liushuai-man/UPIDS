-- 检查数据库编码
SELECT datname, encoding, pg_encoding_to_char(encoding) 
FROM pg_database WHERE datname = 'upids';

-- 检查表编码
SELECT * FROM information_schema.character_sets;

-- 查看sys_user表中的数据
SELECT username, real_name, length(real_name), pg_client_encoding() 
FROM sys_user WHERE username = 'admin';

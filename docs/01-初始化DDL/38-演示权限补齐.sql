-- 演示权限补齐：平台管理员开通跨境联调台与支付操作，否则收银台下单页面进不去
INSERT INTO sys_role_permission (id, role_code, perm_code, created_at)
SELECT 2026121400000001, '10001', 'chaipay:operate', NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM sys_role_permission WHERE role_code = '10001' AND perm_code = 'chaipay:operate');

INSERT INTO sys_role_permission (id, role_code, perm_code, created_at)
SELECT 2026121400000002, '10001', 'payment:operate', NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM sys_role_permission WHERE role_code = '10001' AND perm_code = 'payment:operate');
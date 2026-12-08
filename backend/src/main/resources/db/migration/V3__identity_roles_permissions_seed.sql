-- Roles and permissions (PLAN §6.1, §7.3; spec §4). ADMIN has every permission, CUSTOMER none.
-- Fixed ids keep the rows identical in every environment. No users here: the first admin is created at startup from
-- BOOTSTRAP_ADMIN_* (spec §6.1).

INSERT INTO shop.roles (id, code, name) VALUES
    ('00000000-0000-0000-0000-000000000101', 'ADMIN', 'Administrator'),
    ('00000000-0000-0000-0000-000000000102', 'CUSTOMER', 'Customer');

INSERT INTO shop.permissions (id, code) VALUES
    ('00000000-0000-0000-0000-000000000201', 'catalog:write'),
    ('00000000-0000-0000-0000-000000000202', 'order:manage'),
    ('00000000-0000-0000-0000-000000000203', 'user:manage'),
    ('00000000-0000-0000-0000-000000000204', 'dashboard:read'),
    ('00000000-0000-0000-0000-000000000205', 'settings:write'),
    ('00000000-0000-0000-0000-000000000206', 'audit:read');

INSERT INTO shop.role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM shop.roles r CROSS JOIN shop.permissions p
WHERE r.code = 'ADMIN';

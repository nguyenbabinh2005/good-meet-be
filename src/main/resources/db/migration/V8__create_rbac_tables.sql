CREATE TABLE roles
(
    id          UUID         NOT NULL,
    name        VARCHAR(50)  NOT NULL,
    description VARCHAR(200),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_roles PRIMARY KEY (id)
);

CREATE UNIQUE INDEX ux_roles_name ON roles (upper(name));

CREATE TABLE permissions
(
    id          UUID         NOT NULL,
    code        VARCHAR(100) NOT NULL,
    description VARCHAR(200),
    CONSTRAINT pk_permissions PRIMARY KEY (id)
);

CREATE UNIQUE INDEX ux_permissions_code ON permissions (lower(code));

CREATE TABLE role_permissions
(
    role_id       UUID NOT NULL,
    permission_id UUID NOT NULL,
    CONSTRAINT pk_role_permissions PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_role_permissions_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE CASCADE,
    CONSTRAINT fk_role_permissions_permission FOREIGN KEY (permission_id) REFERENCES permissions (id) ON DELETE CASCADE
);

CREATE TABLE user_roles
(
    user_id     UUID        NOT NULL,
    role_id     UUID        NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    assigned_by UUID,
    CONSTRAINT pk_user_roles PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE CASCADE
);

CREATE TABLE rbac_audit_logs
(
    id              UUID         NOT NULL,
    actor_user_id   UUID,
    action          VARCHAR(50)  NOT NULL,
    target_user_id  UUID,
    role_name       VARCHAR(50),
    permission_code VARCHAR(100),
    detail          VARCHAR(500),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_rbac_audit_logs PRIMARY KEY (id)
);

-- Seed initial roles
INSERT INTO roles (id, name, description)
VALUES ('11111111-1111-1111-1111-111111111101', 'ADMIN', 'Quản trị viên hệ thống - toàn quyền'),
       ('11111111-1111-1111-1111-111111111102', 'MEMBER', 'Người dùng đã đăng ký (quyền mặc định)'),
       ('11111111-1111-1111-1111-111111111103', 'GUEST', 'Khách tham gia cuộc họp không cần tài khoản');

-- Seed initial permissions (resource.action convention)
INSERT INTO permissions (id, code, description)
VALUES ('22222222-2222-2222-2222-222222222201', 'meetings.create', 'Tạo cuộc họp tức thì'),
       ('22222222-2222-2222-2222-222222222202', 'meetings.schedule', 'Lên lịch, dời lịch hoặc huỷ cuộc họp'),
       ('22222222-2222-2222-2222-222222222203', 'meetings.view', 'Xem danh sách, chi tiết cuộc họp và người tham gia'),
       ('22222222-2222-2222-2222-222222222204', 'meetings.manage', 'Kết thúc cuộc họp, mời, kích, tắt mic người tham gia'),
       ('22222222-2222-2222-2222-222222222205', 'recordings.manage', 'Bắt đầu và dừng ghi hình cuộc họp'),
       ('22222222-2222-2222-2222-222222222206', 'recordings.view', 'Xem danh sách bản ghi hình cuộc họp'),
       ('22222222-2222-2222-2222-222222222207', 'breakout.manage', 'Tạo, phân chia và đóng phòng thảo luận nhóm'),
       ('22222222-2222-2222-2222-222222222208', 'breakout.view', 'Xem danh sách phòng thảo luận nhóm'),
       ('22222222-2222-2222-2222-222222222209', 'minutes.generate', 'Tạo biên bản cuộc họp bằng AI'),
       ('22222222-2222-2222-2222-222222222210', 'minutes.view', 'Xem biên bản cuộc họp'),
       ('22222222-2222-2222-2222-222222222211', 'transcripts.manage', 'Bật/tắt ghi chú trực tiếp'),
       ('22222222-2222-2222-2222-222222222212', 'transcripts.view', 'Xem lịch sử bản chép lời cuộc họp'),
       ('22222222-2222-2222-2222-222222222213', 'assistant.manage', 'Bật/tắt trợ lý AI trong cuộc họp'),
       ('22222222-2222-2222-2222-222222222214', 'users.manage', 'Gán và thu hồi vai trò của người dùng'),
       ('22222222-2222-2222-2222-222222222215', 'roles.manage', 'Quản lý vai trò và quyền hạn'),
       ('22222222-2222-2222-2222-222222222216', 'audit.view', 'Xem nhật ký thay đổi phân quyền');

-- ADMIN gets all permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT '11111111-1111-1111-1111-111111111101', id
FROM permissions;

-- MEMBER gets meeting and collaboration permissions (no admin permissions)
INSERT INTO role_permissions (role_id, permission_id)
SELECT '11111111-1111-1111-1111-111111111102', id
FROM permissions
WHERE code IN (
               'meetings.create',
               'meetings.schedule',
               'meetings.view',
               'meetings.manage',
               'recordings.manage',
               'recordings.view',
               'breakout.manage',
               'breakout.view',
               'minutes.generate',
               'minutes.view',
               'transcripts.manage',
               'transcripts.view',
               'assistant.manage'
    );

-- GUEST gets read-only in-meeting permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT '11111111-1111-1111-1111-111111111103', id
FROM permissions
WHERE code IN ('meetings.view', 'recordings.view', 'transcripts.view');

-- Backfill existing users with default MEMBER role
INSERT INTO user_roles (user_id, role_id)
SELECT id, '11111111-1111-1111-1111-111111111102'
FROM users
ON CONFLICT DO NOTHING;

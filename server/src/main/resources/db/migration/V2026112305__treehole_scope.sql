ALTER TABLE unilink_user ADD COLUMN treehole_banned BOOLEAN NOT NULL DEFAULT FALSE;
-- 将旧树洞封禁从校园认证状态迁移到模块权限，保留学校绑定。
UPDATE unilink_user u SET u.treehole_banned=TRUE,u.auth_status='approved'
WHERE u.auth_status='banned' AND u.school_id IS NOT NULL
AND EXISTS(SELECT 1 FROM post p JOIN post_report r ON r.post_id=p.id AND r.school_id=p.school_id WHERE p.author_id=u.id AND p.school_id=u.school_id AND r.action='ban');
ALTER TABLE post_report ADD COLUMN resolved_by BIGINT NULL;

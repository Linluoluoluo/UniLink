-- 移除海南师范大学（hainnu.edu.cn）及其关联数据，仅保留海南大学
DELETE FROM info_favorite
WHERE school_id IN (SELECT id FROM (SELECT id FROM school WHERE email_domain = 'hainnu.edu.cn' OR name = '海南师范大学') s);

DELETE FROM info_item
WHERE school_id IN (SELECT id FROM (SELECT id FROM school WHERE email_domain = 'hainnu.edu.cn' OR name = '海南师范大学') s);

DELETE FROM map_place
WHERE school_id IN (SELECT id FROM (SELECT id FROM school WHERE email_domain = 'hainnu.edu.cn' OR name = '海南师范大学') s);

DELETE FROM competition
WHERE school_id IN (SELECT id FROM (SELECT id FROM school WHERE email_domain = 'hainnu.edu.cn' OR name = '海南师范大学') s);

DELETE FROM skill_tag
WHERE school_id IN (SELECT id FROM (SELECT id FROM school WHERE email_domain = 'hainnu.edu.cn' OR name = '海南师范大学') s);

UPDATE verification_record
SET school_id = NULL
WHERE school_id IN (SELECT id FROM (SELECT id FROM school WHERE email_domain = 'hainnu.edu.cn' OR name = '海南师范大学') s);

UPDATE unilink_user
SET school_id = NULL, auth_status = 'none', verified_email = NULL
WHERE school_id IN (SELECT id FROM (SELECT id FROM school WHERE email_domain = 'hainnu.edu.cn' OR name = '海南师范大学') s);

DELETE FROM school
WHERE email_domain = 'hainnu.edu.cn' OR name = '海南师范大学';

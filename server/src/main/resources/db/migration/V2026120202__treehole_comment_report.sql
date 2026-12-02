-- 树洞举报支持针对单条回复：comment_id 为空表示举报帖子本身，否则举报该帖下的这条回复。
ALTER TABLE post_report
    ADD COLUMN comment_id BIGINT NULL COMMENT '被举报的回复 ID，为空表示举报帖子' AFTER post_id,
    ADD KEY idx_report_comment_reporter (comment_id, reporter_id);

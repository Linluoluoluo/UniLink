package com.unilink.server.entity.info;

import com.baomidou.mybatisplus.annotation.TableName;
import com.unilink.server.entity.BaseEntity;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

public final class InfoModels {
    private InfoModels() { }

    /** 功能 7：校园信息聚合条目（教务 / 讲座 / 招聘 / 后勤），按 schoolId 隔离 */
    @Data
    @EqualsAndHashCode(callSuper = true)
    @TableName("info_item")
    public static class InfoItem extends BaseEntity {
        private Long schoolId;
        private String category;
        private String source;
        private String title;
        private String content;
        private String link;
        private String locationText;
        private LocalDateTime eventTime;
        private Boolean pinned;
        private Boolean hidden;
        private Integer favoriteCount;
        private LocalDateTime publishedAt;
        private Long createdBy;
    }

    /** 「此刻的校园」卡片的数据行：本校招募中的搭子局 / 地图新帖 / 回校局 */
    @Data
    public static class MomentRow {
        private Long id;
        private String type;
        private String title;
        private String locationText;
        private LocalDateTime time;
        private Integer joinedCount;
        private Integer capacity;
    }
}

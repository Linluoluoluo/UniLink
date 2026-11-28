package com.unilink.server.service.buddy;

import com.unilink.server.common.BizException;
import com.unilink.server.common.ErrorCode;
import java.util.List;
import java.util.Map;

/** Shared production vocabulary kept in step with scripts/ai_matching/data/final_label_schema.json. */
public final class BuddyActivityCatalog {
    public record Category(String value, String label, List<String> projects, List<String> keywords) { }

    public static final List<Category> CATEGORIES = List.of(
            new Category("meal", "吃饭",
                    List.of("食堂约饭", "校外聚餐", "探店", "夜宵", "下午茶或咖啡"),
                    List.of("聊天", "尝鲜", "庆祝", "快速用餐", "拍照", "小范围", "轻松交流")),
            new Category("sport", "运动",
                    List.of("羽毛球", "篮球", "足球", "乒乓球", "排球", "跑步", "健身", "骑行", "游泳", "射箭", "武术"),
                    List.of("新手", "练发球", "双打", "对抗", "轻松", "规律训练", "赛前练习", "互相指导")),
            new Category("study", "学习自习",
                    List.of("期末复习", "考研备考", "课程作业", "语言学习", "共同阅读", "学科答疑"),
                    List.of("安静复习", "互相答疑", "番茄钟", "冲刺", "背单词", "刷题", "共同阅读", "资料共享")),
            new Category("carpool", "出行拼车",
                    List.of("高铁站接驳", "机场接驳", "汽车站接驳", "校区之间出行", "市区出行", "返校出行"),
                    List.of("少量行李", "提前沟通", "准时出发", "可分摊", "同行照应", "临近出发")),
            new Category("leisure", "休闲娱乐",
                    List.of("桌游", "看电影", "逛展", "摄影", "散步", "唱歌", "跳舞", "画画", "练琴"),
                    List.of("新手友好", "拍照", "轻松聊天", "周末", "小范围", "体验为主", "共同创作")),
            new Category("campus", "校园活动",
                    List.of("听讲座", "参加社团活动", "志愿活动", "参观校园", "运动会", "招聘会"),
                    List.of("结伴参加", "活动交流", "志愿服务", "现场学习", "共同报名", "会后交流")));

    private static final Map<String, Category> BY_VALUE = CATEGORIES.stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(Category::value, category -> category));

    private BuddyActivityCatalog() { }

    public static boolean supportsCategory(String category) { return BY_VALUE.containsKey(category); }

    public static void requireProject(String category, String project) {
        Category item = BY_VALUE.get(category);
        if (item == null || project == null || !item.projects().contains(project)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "活动项目与活动类型不匹配");
        }
    }

    public static void requireKeywords(List<String> keywords) {
        if (keywords == null || keywords.isEmpty() || keywords.size() > 5) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择 1 至 5 个关键词");
        }
        if (keywords.stream().anyMatch(value -> value == null || value.isBlank() || value.trim().length() > 20)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "关键词不能为空且每项不超过 20 字");
        }
        if (keywords.stream().map(String::trim).distinct().count() != keywords.size()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "关键词不能重复");
        }
    }
}

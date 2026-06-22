package com.chen.agent.prompt;

import java.util.List;

public record TravelPlan(
    // ===== 行程概览 =====
    String destination,          // 目的地
    int totalDays,               // 总天数
    String budget,               // 预算档次：经济型 / 舒适型 / 豪华型
    String overview,             // 行程概览（自然语言，2-3 句话）
    List<String> highlights,     // 行程亮点关键词（3-5 个）

    // ===== 每日行程 =====
    List<DailyPlan> dailyPlans,

    // ===== 预算明细 =====
    BudgetBreakdown budgetBreakdown,

    // ===== 实用贴士 =====
    List<String> tips            // 天气、交通、预订提醒等
) {
    public record DailyPlan(
        int day,                 // 第几天
        String theme,            // 当日主题（如"古城漫步日"）
        List<Activity> morning,  // 上午活动
        List<Activity> afternoon,// 下午活动
        List<Activity> evening,  // 晚间活动
        List<String> meals       // 当日美食推荐（早/中/晚）
    ) {}

    public record Activity(
        String name,             // 景点/活动名称
        String description,      // 一句话描述
        String duration,         // 预估时长（如 "2小时"）
        String cost              // 大致费用（如 "免费" / "约80元"）
    ) {}

    public record BudgetBreakdown(
        String total,            // 总预算
        String accommodation,    // 住宿
        String food,             // 餐饮
        String transportation,   // 交通
        String attractions,      // 门票
        String other             // 其他（购物/纪念品等）
    ) {}
}

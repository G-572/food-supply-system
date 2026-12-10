package com.foodsupply.module.dashboard.vo;

import lombok.Data;

import java.util.List;

/**
 * 首页数据。三类角色返回同一套结构，只是卡片和待办的内容不同，
 * 前端按这个结构渲染，不用为每个角色写一套页面。
 */
@Data
public class DashboardVO {

    /** ADMIN / PURCHASER / SUPPLIER */
    private String role;

    private List<StatVO> stats;

    /** 待办区的标题，前端可以不展示 */
    private String todoTitle;

    /** 点待办里的"去处理"默认跳哪个路由，单条带 link 的以单条为准 */
    private String todoLink;

    private List<TodoVO> todos;

    /** 待办总条数，列表只取前几条，这里给的是全量 */
    private Integer todoTotal;
}

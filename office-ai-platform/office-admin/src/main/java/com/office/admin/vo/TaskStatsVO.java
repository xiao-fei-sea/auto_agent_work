package com.office.admin.vo;

import java.util.List;

import lombok.Data;

/**
 * 任务统计（W7.1.1）：状态分布、优先级分布、部门 Top5、完成率与逾期率。
 */
@Data
public class TaskStatsVO {

    private List<NameValue> statusCounts;

    private List<NameValue> priorityCounts;

    /** 部门任务量 Top5 */
    private List<NameValue> deptTop;

    private Double doneRate;

    private Double overdueRate;

    @Data
    public static class NameValue {

        private String name;

        private Long value;

        public NameValue() {
        }

        public NameValue(String name, Long value) {
            this.name = name;
            this.value = value;
        }
    }
}

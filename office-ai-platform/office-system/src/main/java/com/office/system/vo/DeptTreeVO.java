package com.office.system.vo;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * 部门树节点响应（GET /api/dept/tree）。
 */
@Data
public class DeptTreeVO {

    private Long id;

    private String deptName;

    private Long parentId;

    private Long leaderId;

    /** 负责人姓名，未设置时为空 */
    private String leaderName;

    private Integer status;

    private List<DeptTreeVO> children = new ArrayList<>();
}

package com.office.common.utils;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.office.common.result.PageResult;

/**
 * 分页转换工具。
 */
public final class PageUtils {

    private PageUtils() {
    }

    /**
     * MyBatis-Plus 分页对象转换为统一响应分页结构。
     *
     * @param page 分页查询结果
     */
    public static <T> PageResult<T> toPageResult(IPage<T> page) {
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }
}

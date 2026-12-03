package com.office.admin.service;

import java.util.List;

import com.office.admin.vo.SysConfigVO;

/**
 * 系统配置服务（M1 403 验收载体，W7.1 完善增改接口）。
 */
public interface SysConfigService {

    /**
     * 查询全部系统配置（config:list 权限）。
     */
    List<SysConfigVO> listAll();
}

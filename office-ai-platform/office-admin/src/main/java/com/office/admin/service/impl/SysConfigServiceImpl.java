package com.office.admin.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.office.admin.entity.SysConfig;
import com.office.admin.mapper.SysConfigMapper;
import com.office.admin.service.SysConfigService;
import com.office.admin.vo.SysConfigVO;

import jakarta.annotation.Resource;

/**
 * 系统配置服务实现（M1 403 验收载体，W7.1 完善增改接口）。
 */
@Service
public class SysConfigServiceImpl implements SysConfigService {

    @Resource
    private SysConfigMapper configMapper;

    @Override
    public List<SysConfigVO> listAll() {
        List<SysConfig> configs = configMapper.selectList(new LambdaQueryWrapper<SysConfig>()
                .orderByAsc(SysConfig::getConfigKey));
        return configs.stream().map(c -> {
            SysConfigVO vo = new SysConfigVO();
            vo.setId(c.getId());
            vo.setConfigKey(c.getConfigKey());
            vo.setConfigValue(c.getConfigValue());
            vo.setDescription(c.getDescription());
            return vo;
        }).toList();
    }
}

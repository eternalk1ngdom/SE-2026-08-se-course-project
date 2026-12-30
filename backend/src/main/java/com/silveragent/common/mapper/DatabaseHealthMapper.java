package com.silveragent.common.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 数据库连通性轻量检查 Mapper（用于健康检查接口与基础 MyBatis 扫描初始化）
 */
@Mapper
public interface DatabaseHealthMapper {

    @Select("SELECT 1")
    Integer ping();
}

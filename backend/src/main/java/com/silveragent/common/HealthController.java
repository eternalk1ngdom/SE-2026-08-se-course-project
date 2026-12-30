package com.silveragent.common;

import com.silveragent.common.mapper.DatabaseHealthMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 系统与数据库健康检查接口
 */
@Tag(name = "系统健康检查")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class HealthController {

    private final DatabaseHealthMapper databaseHealthMapper;

    @Operation(summary = "健康检查", description = "验证后端服务与 MySQL 数据库均已正常连通")
    @GetMapping("/health")
    public Result<Map<String, String>> health() {
        String dbStatus = "UP";
        try {
            Integer ping = databaseHealthMapper.ping();
            if (ping == null || ping != 1) {
                dbStatus = "DOWN";
            }
        } catch (Exception ex) {
            dbStatus = "DOWN";
        }
        Map<String, String> info = new LinkedHashMap<>();
        info.put("status", "UP");
        info.put("database", dbStatus);
        info.put("service", "silver-followup-backend");
        info.put("group", "SE-2026-08");
        return Result.ok(info);
    }
}

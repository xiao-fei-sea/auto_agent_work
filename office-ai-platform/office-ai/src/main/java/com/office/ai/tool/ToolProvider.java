package com.office.ai.tool;

/**
 * 工具提供者标记接口（W3.3.1）。
 *
 * <p>实现类由 Spring 管理，其 {@link OfficeTool} 标注的方法会在启动时注册到
 * {@link ToolRegistry}。</p>
 */
public interface ToolProvider {
}

package com.aegisgate.trade.management.analytics;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RequestLogMapper {
  @Select(
      "<script>SELECT id,request_id,tenant_id,model_name,upstream_model,upstream_node,"
          + "prompt_tokens,completion_tokens,consume_tokens,cost_amount,currency,status,http_status,"
          + "latency_ms,ttft_ms,fallback_triggered,error_code,created_at FROM t_token_billing_log "
          + "WHERE id &lt; #{cursor} AND created_at >= #{filter.from} "
          + "<if test='filter.model != null'>AND model_name=#{filter.model} </if>"
          + "<if test='filter.status != null'>AND status=#{filter.status} </if>"
          + "<if test='filter.tenantId != null'>AND tenant_id=#{filter.tenantId} </if>"
          + "ORDER BY id DESC LIMIT #{limit}</script>")
  List<RequestLog> list(
      @Param("filter") RequestFilter filter,
      @Param("cursor") long cursor,
      @Param("limit") int limit);
}

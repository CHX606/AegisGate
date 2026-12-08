package com.aegisgate.trade.billing;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface BillingMapper {
  @Insert(
      "INSERT INTO t_token_billing_log "
          + "(request_id,tenant_id,model_name,prompt_tokens,completion_tokens,consume_tokens,"
          + "cost_amount,upstream_node,fallback_triggered,upstream_model,input_price,output_price,"
          + "currency,status,http_status,latency_ms,ttft_ms,error_code,created_at) VALUES "
          + "(#{requestId},#{tenantId},#{modelName},#{promptTokens},#{completionTokens},"
          + "#{consumeTokens},#{costAmount},#{upstreamNode},#{fallbackTriggered},#{upstreamModel},"
          + "#{inputPrice},#{outputPrice},#{currency},#{status},#{httpStatus},#{latencyMs},#{ttftMs},#{errorCode},UTC_TIMESTAMP(6))")
  int insert(BillingUsage usage);

  @Select(
      "SELECT request_id,tenant_id,model_name,prompt_tokens,completion_tokens,"
          + "consume_tokens,cost_amount,upstream_node,fallback_triggered,upstream_model,input_price,"
          + "output_price,currency,status,http_status,latency_ms,ttft_ms,error_code "
          + "FROM t_token_billing_log WHERE request_id = #{id}")
  BillingUsage find(String id);

  @Select(
      "SELECT id,tenant_id,consume_tokens,model_name,cost_amount "
          + "FROM t_token_billing_log WHERE tenant_id = #{tenantId} AND id < #{cursor} "
          + "ORDER BY id DESC LIMIT #{limit}")
  List<BillingRow> seek(
      @Param("tenantId") long tenantId, @Param("cursor") long cursor, @Param("limit") int limit);

  @Select(
      "SELECT * FROM t_token_billing_log WHERE tenant_id = #{tenantId} "
          + "ORDER BY id DESC LIMIT #{offset}, #{limit}")
  List<BillingRow> offset(
      @Param("tenantId") long tenantId, @Param("offset") int offset, @Param("limit") int limit);
}

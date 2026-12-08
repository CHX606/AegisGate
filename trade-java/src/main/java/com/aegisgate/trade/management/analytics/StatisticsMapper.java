package com.aegisgate.trade.management.analytics;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface StatisticsMapper {
  String PERIOD =
      " FROM t_token_billing_log WHERE created_at >= #{from} AND created_at <= UTC_TIMESTAMP(6) ";
  String GROUP_FIELDS =
      "COUNT(*) AS requests, COALESCE(SUM(consume_tokens),0) AS total_tokens, "
          + "COALESCE(SUM(cost_amount),0) AS total_cost ";

  @Select(
      "SELECT COUNT(*) AS requests,COALESCE(SUM(prompt_tokens),0) AS prompt_tokens,"
          + "COALESCE(SUM(completion_tokens),0) AS completion_tokens,"
          + "COALESCE(SUM(consume_tokens),0) AS total_tokens,COALESCE(SUM(cost_amount),0) AS total_cost,"
          + "COALESCE(100.0 * SUM(status='SUCCESS') / NULLIF(COUNT(*),0),0) AS success_rate,"
          + "COALESCE(AVG(latency_ms),0) AS avg_latency_ms,COALESCE(AVG(NULLIF(ttft_ms,0)),0) AS avg_ttft_ms"
          + PERIOD)
  UsageSummary summary(LocalDateTime from);

  @Select(
      "SELECT DATE(created_at) AS date,"
          + GROUP_FIELDS
          + PERIOD
          + "GROUP BY DATE(created_at) ORDER BY date")
  List<DailyUsage> daily(LocalDateTime from);

  @Select(
      "SELECT model_name AS name,"
          + GROUP_FIELDS
          + PERIOD
          + "GROUP BY model_name ORDER BY total_cost DESC LIMIT 100")
  List<UsageGroup> models(LocalDateTime from);

  @Select(
      "SELECT upstream_node AS name,"
          + GROUP_FIELDS
          + PERIOD
          + "GROUP BY upstream_node ORDER BY total_cost DESC LIMIT 100")
  List<UsageGroup> channels(LocalDateTime from);
}

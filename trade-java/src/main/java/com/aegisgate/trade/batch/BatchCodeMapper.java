package com.aegisgate.trade.batch;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface BatchCodeMapper {
  @Insert(
      "INSERT INTO t_voucher_batch_code (batch_no,code,shard_key,status) "
          + "VALUES (#{batchNo},#{code},#{shardKey},'NEW')")
  int insert(
      @Param("batchNo") String batchNo,
      @Param("code") String code,
      @Param("shardKey") int shardKey);

  @Select("SELECT COUNT(*) FROM t_voucher_batch_code WHERE batch_no = #{batchNo}")
  long count(String batchNo);

  @Select(
      "SELECT code,status FROM t_voucher_batch_code "
          + "WHERE batch_no = #{batchNo} AND shard_key = #{shardKey}")
  List<CodeState> states(@Param("batchNo") String batchNo, @Param("shardKey") int shardKey);

  record CodeState(String code, String status) {}
}

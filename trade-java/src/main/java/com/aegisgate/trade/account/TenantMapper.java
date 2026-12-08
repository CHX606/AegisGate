package com.aegisgate.trade.account;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface TenantMapper {
  @Select("SELECT * FROM t_tenant_account WHERE api_key_hash = #{hash}")
  TenantAccount findByHash(String hash);

  @Select("SELECT * FROM t_tenant_account WHERE id = #{id}")
  TenantAccount find(long id);

  @Update(
      "UPDATE t_tenant_account SET token_balance = token_balance - #{tokens}, "
          + "version = version + 1 WHERE id = #{id}")
  int debit(@Param("id") long id, @Param("tokens") long tokens);

  @Update(
      "UPDATE t_tenant_account SET qps_limit = #{qps}, version = version + 1 " + "WHERE id = #{id}")
  int quota(@Param("id") long id, @Param("qps") int qps);
}

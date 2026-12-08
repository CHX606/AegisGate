package com.aegisgate.trade.management.tenant;

import com.aegisgate.trade.account.TenantAccount;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface TenantAdminMapper {
  @Select("SELECT * FROM t_tenant_account ORDER BY id DESC LIMIT 1000")
  List<TenantAccount> all();

  @Insert(
      "INSERT INTO t_tenant_account(id,api_key_hash,name,token_balance,qps_limit,enabled) "
          + "VALUES(#{id},#{hash},#{body.name},#{body.tokenBalance},#{body.qpsLimit},TRUE)")
  int create(
      @Param("id") long id, @Param("hash") String hash, @Param("body") TenantInputs.Create body);

  @Update(
      "UPDATE t_tenant_account SET name=#{body.name},enabled=#{body.enabled},"
          + "qps_limit=#{body.qpsLimit},version=version+1 WHERE id=#{id}")
  int update(@Param("id") long id, @Param("body") TenantInputs.Update body);

  @Update("UPDATE t_tenant_account SET api_key_hash=#{hash},version=version+1 WHERE id=#{id}")
  int rotate(@Param("id") long id, @Param("hash") String hash);
}

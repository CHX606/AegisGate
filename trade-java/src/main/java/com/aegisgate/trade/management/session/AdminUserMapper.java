package com.aegisgate.trade.management.session;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AdminUserMapper {
  @Select("SELECT id,username,password_hash,created_at FROM t_admin_user WHERE id=1")
  AdminUser owner();

  @Insert("INSERT INTO t_admin_user(id,username,password_hash) VALUES(1,#{username},#{hash})")
  int create(@Param("username") String username, @Param("hash") String hash);
}

package com.aegisgate.trade.management.channel;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ChannelMapper {
  @Select("SELECT * FROM t_gateway_channel ORDER BY id")
  List<Channel> all();

  @Select("SELECT * FROM t_gateway_channel WHERE id=#{id}")
  Channel find(long id);

  @Insert(
      "INSERT INTO t_gateway_channel(name,base_url,api_key_ciphertext,weight,enabled) "
          + "VALUES(#{body.name},#{url},#{secret},#{body.weight},#{body.enabled})")
  int insert(
      @Param("body") ChannelInput body, @Param("url") String url, @Param("secret") String secret);

  @Select("SELECT LAST_INSERT_ID()")
  long lastId();

  @Update(
      "UPDATE t_gateway_channel SET name=#{body.name},base_url=#{url},"
          + "api_key_ciphertext=#{secret},weight=#{body.weight},enabled=#{body.enabled} WHERE id=#{id}")
  int update(
      @Param("id") long id,
      @Param("body") ChannelInput body,
      @Param("url") String url,
      @Param("secret") String secret);

  @Delete("DELETE FROM t_gateway_channel WHERE id=#{id}")
  int delete(long id);
}

package com.aegisgate.trade.messaging;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OutboxMapper {
  @Insert(
      "INSERT INTO t_outbox_event (event_key,event_type,payload,created_at) "
          + "VALUES (#{key},#{type},#{payload},NOW(6))")
  int insert(
      @Param("key") String key, @Param("type") String type, @Param("payload") String payload);

  @Select(
      "SELECT id,event_key,event_type,payload FROM t_outbox_event "
          + "WHERE published_at IS NULL ORDER BY id LIMIT 100")
  List<OutboxEvent> pending();

  @Update(
      "UPDATE t_outbox_event SET published_at = NOW(6) "
          + "WHERE id = #{id} AND published_at IS NULL")
  int published(long id);
}

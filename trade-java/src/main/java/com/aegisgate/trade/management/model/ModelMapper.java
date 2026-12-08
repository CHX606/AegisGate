package com.aegisgate.trade.management.model;

import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface ModelMapper {
  String FIELDS = "id,alias,display_name,input_price,output_price,enabled";

  @Select("SELECT " + FIELDS + " FROM t_model_alias ORDER BY id")
  List<ModelRow> all();

  @Select("SELECT " + FIELDS + " FROM t_model_alias WHERE id=#{id}")
  ModelRow find(long id);

  @Select("SELECT COUNT(*) FROM t_model_alias WHERE alias=#{alias}")
  int countAlias(String alias);

  @Select("SELECT channel_id,upstream_model FROM t_model_route WHERE model_id=#{id} ORDER BY id")
  List<ModelRoute> routes(long id);

  @Select("SELECT model_id,channel_id,upstream_model FROM t_model_route ORDER BY id")
  List<BoundRoute> allRoutes();

  record BoundRoute(long modelId, long channelId, String upstreamModel) {
    ModelRoute route() {
      return new ModelRoute(channelId, upstreamModel);
    }
  }

  @Insert(
      "INSERT INTO t_model_alias(alias,display_name,input_price,output_price,enabled) "
          + "VALUES(#{alias},#{displayName},#{inputPrice},#{outputPrice},#{enabled})")
  int insert(ModelInput body);

  @Select("SELECT LAST_INSERT_ID()")
  long lastId();

  @Update(
      "UPDATE t_model_alias SET alias=#{body.alias},display_name=#{body.displayName},"
          + "input_price=#{body.inputPrice},output_price=#{body.outputPrice},enabled=#{body.enabled} WHERE id=#{id}")
  int update(@Param("id") long id, @Param("body") ModelInput body);

  @Delete("DELETE FROM t_model_route WHERE model_id=#{id}")
  int clearRoutes(long id);

  @Insert(
      "INSERT INTO t_model_route(model_id,channel_id,upstream_model) "
          + "VALUES(#{id},#{route.channelId},#{route.upstreamModel})")
  int addRoute(@Param("id") long id, @Param("route") ModelRoute route);

  @Delete("DELETE FROM t_model_alias WHERE id=#{id}")
  int delete(long id);
}

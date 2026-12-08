package com.aegisgate.trade.order;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OrderMapper {
  @Select("SELECT * FROM t_voucher_order ORDER BY order_id DESC LIMIT #{limit}")
  List<VoucherOrder> latest(int limit);

  @Insert(
      "INSERT INTO t_voucher_order (order_id,user_id,voucher_id,status,version,created_at) "
          + "VALUES (#{orderId},#{userId},#{voucherId},'UNPAID',0,UTC_TIMESTAMP(6))")
  int insert(Reservation reservation);

  @Select("SELECT * FROM t_voucher_order WHERE order_id = #{id}")
  VoucherOrder find(long id);

  @Select("SELECT * FROM t_voucher_order WHERE user_id = #{userId} AND voucher_id = #{voucherId}")
  VoucherOrder existing(@Param("userId") long userId, @Param("voucherId") long voucherId);

  @Update(
      "UPDATE t_voucher_order SET status = 'PAID', version = version + 1 "
          + "WHERE order_id = #{id} AND user_id = #{userId} AND status = 'UNPAID' "
          + "AND version = #{version} AND created_at > "
          + "TIMESTAMPADD(MICROSECOND, -(#{ttlMs} * 1000), UTC_TIMESTAMP(6))")
  int pay(
      @Param("id") long id,
      @Param("userId") long userId,
      @Param("version") int version,
      @Param("ttlMs") long ttlMs);

  @Update(
      "UPDATE t_voucher_order SET status = 'CLOSED', version = version + 1 "
          + "WHERE order_id = #{id} AND status = 'UNPAID' AND version = #{version} "
          + "AND created_at <= TIMESTAMPADD(MICROSECOND, -(#{ttlMs} * 1000), UTC_TIMESTAMP(6))")
  int close(@Param("id") long id, @Param("version") int version, @Param("ttlMs") long ttlMs);

  @Select(
      "SELECT * FROM t_voucher_order WHERE status = 'UNPAID' AND created_at <= "
          + "TIMESTAMPADD(MICROSECOND, -(#{ttlMs} * 1000), UTC_TIMESTAMP(6)) "
          + "ORDER BY created_at LIMIT 100")
  List<VoucherOrder> expired(long ttlMs);
}

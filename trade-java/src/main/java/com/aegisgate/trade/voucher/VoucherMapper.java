package com.aegisgate.trade.voucher;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface VoucherMapper {
  @Select("SELECT * FROM t_voucher_seckill WHERE id = #{id}")
  Voucher find(long id);

  @Update(
      "UPDATE t_voucher_seckill SET stock = stock - 1, version = version + 1 "
          + "WHERE id = #{id} AND stock > 0 AND start_time <= UTC_TIMESTAMP(6) "
          + "AND end_time > UTC_TIMESTAMP(6)")
  int deduct(long id);

  @Update(
      "UPDATE t_voucher_seckill SET stock = stock + 1, version = version + 1 " + "WHERE id = #{id}")
  int restore(long id);
}

package com.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blog.entity.SeckillVoucher;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SeckillVoucherMapper extends BaseMapper<SeckillVoucher> {
    /**
     * 原子扣减秒杀库存（仅库存大于 0 时成功）。
     */
    @Update("UPDATE tb_seckill_voucher SET stock = stock - 1, update_time = NOW() WHERE voucher_id = #{voucherId} AND stock > 0 AND is_deleted = 0")
    int decreaseStock(@Param("voucherId") Long voucherId);

    /**
     * 启动时批量重置秒杀券时间窗。
     */
    @Update("UPDATE tb_seckill_voucher SET begin_time = #{beginTime}, end_time = #{endTime}, update_time = NOW() WHERE is_deleted = 0")
    int resetAllTimeWindow(@Param("beginTime") LocalDateTime beginTime, @Param("endTime") LocalDateTime endTime);

    /**
     * 按 voucher_id 批量查询优惠券信息。
     */
    @Select({
            "<script>",
            "SELECT * FROM tb_seckill_voucher WHERE is_deleted = 0 AND voucher_id IN ",
            "<foreach collection='voucherIds' item='id' open='(' separator=',' close=')'>",
            "#{id}",
            "</foreach>",
            "</script>"
    })
    List<SeckillVoucher> listByVoucherIds(@Param("voucherIds") List<Long> voucherIds);
}

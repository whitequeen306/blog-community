package com.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blog.entity.VoucherOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface VoucherOrderMapper extends BaseMapper<VoucherOrder> {
    /**
     * 统计用户对某秒杀券的已下单数量。
     */
    @Select("SELECT COUNT(1) FROM tb_voucher_order WHERE user_id = #{userId} AND voucher_id = #{voucherId} AND is_deleted = 0")
    int countByUserAndVoucher(@Param("userId") Long userId, @Param("voucherId") Long voucherId);

    /**
     * 查询用户可用优惠券 ID 列表（去重）。
     */
    @Select("SELECT DISTINCT voucher_id FROM tb_voucher_order WHERE user_id = #{userId} AND is_deleted = 0")
    List<Long> listVoucherIdsByUserId(@Param("userId") Long userId);

    /**
     * 使用一张优惠券（逻辑删除一条订单记录）。
     */
    @Update("UPDATE tb_voucher_order SET is_deleted = 1 WHERE user_id = #{userId} AND voucher_id = #{voucherId} AND is_deleted = 0 LIMIT 1")
    int consumeOneByUserAndVoucher(@Param("userId") Long userId, @Param("voucherId") Long voucherId);
}

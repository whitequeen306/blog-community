package com.blog.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.blog.dto.CodeDTO;
import com.blog.dto.ChangePasswordDTO;
import com.blog.dto.ForgotPasswordDTO;
import com.blog.dto.LoginDTO;
import com.blog.dto.Result;
import com.blog.dto.UserUpdateDTO;
import com.blog.dto.VipUpgradeDTO;
import com.blog.dto.vo.VipCouponOptionVO;
import com.blog.entity.User;

import java.util.List;

public interface IUserService extends IService<User> {
    /**
     * 发送登录验证码。
     */
    Result<Object> sendCode(CodeDTO dto);

    /**
     * 登录（支持验证码登录或密码登录）。
     */
    Result<Object> login(LoginDTO dto);

    /**
     * 忘记密码：验证码校验通过后将密码重置为默认值。
     */
    Result<Object> forgotPassword(ForgotPasswordDTO dto);

    /**
     * 已登录用户修改密码（需校验旧密码且新旧不同）。
     */
    Result<Object> changePassword(ChangePasswordDTO dto);

    /**
     * 查询当前用户信息。
     */
    Result<Object> info();

    /**
     * 查询指定用户公开主页信息。
     */
    Result<Object> profile(Long userId);

    /**
     * 更新当前用户信息。
     */
    Result<Object> updateInfo(UserUpdateDTO dto);

    /**
     * 查询成为 VIP 可使用的优惠券与价格信息。
     */
    Result<Object> vipOptions();

    /**
     * 支付并升级为 VIP（可选使用优惠券）。
     */
    Result<Object> upgradeVip(VipUpgradeDTO dto);

    /**
     * 当前用户可用于抵扣的秒杀券列表（与 {@link #vipOptions()} 中 coupons 同源）。
     */
    List<VipCouponOptionVO> listDiscountCouponsForViewer(Long userId);

    /**
     * 查询指定用户关注列表。
     */
    Result<Object> followingList(Long userId, Long page, Long size);

    /**
     * 查询指定用户粉丝列表。
     */
    Result<Object> fansList(Long userId, Long page, Long size);
}

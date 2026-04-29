package com.blog.controller;

import com.blog.dto.CodeDTO;
import com.blog.dto.ChangePasswordDTO;
import com.blog.dto.ForgotPasswordDTO;
import com.blog.dto.LoginDTO;
import com.blog.dto.Result;
import com.blog.dto.UserUpdateDTO;
import com.blog.dto.VipUpgradeDTO;
import com.blog.service.IUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {
    private final IUserService userService;

    /**
     * 发送短信验证码（调试环境会回传验证码）。
     */
    @PostMapping("/code")
    public Result<Object> sendCode(@RequestBody @Valid CodeDTO dto) {
        return userService.sendCode(dto);
    }

    /**
     * 使用手机号 + 验证码或密码登录，成功后返回 token 与用户信息。
     */
    @PostMapping("/login")
    public Result<Object> login(@RequestBody @Valid LoginDTO dto) {
        return userService.login(dto);
    }

    /**
     * 忘记密码：验证码通过后将密码重置为默认密码。
     */
    @PostMapping("/password/forgot")
    public Result<Object> forgotPassword(@RequestBody @Valid ForgotPasswordDTO dto) {
        return userService.forgotPassword(dto);
    }

    /**
     * 修改登录密码：需校验旧密码，且新旧密码不能相同。
     */
    @PostMapping("/password/change")
    public Result<Object> changePassword(@RequestBody @Valid ChangePasswordDTO dto) {
        return userService.changePassword(dto);
    }

    /**
     * 获取当前登录用户资料。
     */
    @GetMapping("/info")
    public Result<Object> info() {
        return userService.info();
    }

    /**
     * 获取指定用户公开主页资料。
     */
    @GetMapping("/profile/{id}")
    public Result<Object> profile(@PathVariable Long id) {
        return userService.profile(id);
    }

    /**
     * 更新当前登录用户资料（昵称、头像、简介）。
     */
    @PutMapping("/info")
    public Result<Object> updateInfo(@RequestBody UserUpdateDTO dto) {
        return userService.updateInfo(dto);
    }

    /**
     * 查询成为 VIP 可用的优惠券与支付金额。
     */
    @GetMapping("/vip/options")
    public Result<Object> vipOptions() {
        return userService.vipOptions();
    }

    /**
     * 支付并升级为 VIP（模拟支付成功）。
     */
    @PostMapping("/vip/upgrade")
    public Result<Object> upgradeVip(@RequestBody(required = false) VipUpgradeDTO dto) {
        return userService.upgradeVip(dto == null ? new VipUpgradeDTO() : dto);
    }

    /**
     * 查询指定用户关注列表。
     */
    @GetMapping("/{id}/following")
    public Result<Object> followingList(@PathVariable Long id,
                                        @RequestParam(required = false, defaultValue = "1") Long page,
                                        @RequestParam(required = false, defaultValue = "20") Long size) {
        return userService.followingList(id, page, size);
    }

    /**
     * 查询指定用户粉丝列表。
     */
    @GetMapping("/{id}/fans")
    public Result<Object> fansList(@PathVariable Long id,
                                   @RequestParam(required = false, defaultValue = "1") Long page,
                                   @RequestParam(required = false, defaultValue = "20") Long size) {
        return userService.fansList(id, page, size);
    }
}

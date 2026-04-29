package com.blog.service.impl;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.blog.dto.CodeDTO;
import com.blog.dto.ChangePasswordDTO;
import com.blog.dto.ForgotPasswordDTO;
import com.blog.dto.LoginDTO;
import com.blog.dto.Result;
import com.blog.dto.UserUpdateDTO;
import com.blog.dto.VipUpgradeDTO;
import com.blog.dto.vo.FollowUserVO;
import com.blog.dto.vo.VipCouponOptionVO;
import com.blog.dto.vo.UserVO;
import com.blog.entity.Follow;
import com.blog.entity.SeckillVoucher;
import com.blog.entity.User;
import com.blog.mapper.ArticleMapper;
import com.blog.mapper.FollowMapper;
import com.blog.mapper.SeckillVoucherMapper;
import com.blog.mapper.VoucherOrderMapper;
import com.blog.service.IUserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import com.blog.mapper.UserMapper;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static com.blog.constants.RedisKeyConstants.CODE_KEY;

@Slf4j
@Service
public class IUserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService  {
    private static final BigDecimal VIP_PRICE = new BigDecimal("888.00");
    private static final String CACHE_HOT_AUTHORS = "cache:hot:authors:";

    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private ArticleMapper articleMapper;
    @Autowired
    private FollowMapper followMapper;
    @Autowired
    private VoucherOrderMapper voucherOrderMapper;
    @Autowired
    private SeckillVoucherMapper seckillVoucherMapper;

    /**
     * 生成并发送验证码（当前实现会把验证码返回给前端，便于本地联调）。
     */
    @Override
    public Result<Object> sendCode(CodeDTO dto) {
       String phone = dto.getPhone() == null ? "" : dto.getPhone();
       String codeKey=CODE_KEY + phone;
         String code= RandomUtil.randomNumbers (6);
       stringRedisTemplate.opsForValue ().set (codeKey, Objects.requireNonNull(code),1, TimeUnit.MINUTES);
       log.info ("验证码是：{}",code);
        Map<String, Object> data = new HashMap<>();
        data.put("code", code);
        return Result.ok(data);
    }

    /**
     * 登录（验证码 / 密码 二选一），首次登录会自动创建用户。
     */
    @Override
    public Result<Object> login(LoginDTO dto) {
        String phone = dto.getPhone() == null ? "" : dto.getPhone();
        String loginCode = StrUtil.trimToEmpty(dto.getCode());
        String loginPassword = StrUtil.trimToEmpty(dto.getPassword());
        boolean byCode = StrUtil.isNotBlank(loginCode);
        boolean byPassword = StrUtil.isNotBlank(loginPassword);
        if (!byCode && !byPassword) {
            return Result.fail("请输入验证码或密码");
        }
        if (byCode) {
            String codeKey = CODE_KEY + phone;
            String code = stringRedisTemplate.opsForValue().get(codeKey);
            if (code == null) {
                return Result.fail("验证码已过期");
            }
            if (!code.equals(loginCode)) {
                return Result.fail("验证码错误");
            }
        }

        User user = lambdaQuery().eq(User::getPhone, phone).one();
        if (user == null) {
            user = new User();
            user.setId(null);
            user.setPhone(phone);
            String initPlain = byPassword ? loginPassword : defaultInitialPassword();
            user.setPassword(hashPassword(phone, initPlain));
            user.setNickname("用户_" +RandomUtil.randomString (10));
            user.setAvatar("https://images.unsplash.com/photo-1520975958225-ae35713f11ff?auto=format&fit=crop&w=256&q=80");
            user.setIntro("一句简短的自我介绍，像页脚的小字。");
            user.setVipStatus(false);
            user.setLikeCount(0);
            user.setFollowCount(0);
            user.setFansCount(0);
            user.setCreateTime(LocalDateTime.now());
            user.setUpdateTime(LocalDateTime.now());
            save(user);
        } else {
            if (byPassword) {
                if (StrUtil.isBlank(user.getPassword())) {
                    user.setPassword(hashPassword(phone, defaultInitialPassword()));
                    user.setUpdateTime(LocalDateTime.now());
                    updateById(user);
                }
                if (!StrUtil.equals(user.getPassword(), hashPassword(phone, loginPassword))) {
                    return Result.fail("密码错误");
                }
            }
        }

        if (user.getId() != null && byCode && byPassword) {
            // 验证码登录同时提交了 password，则视为更新登录密码
            user.setPassword(hashPassword(phone, loginPassword));
            user.setUpdateTime(LocalDateTime.now());
            updateById(user);
        }
        StpUtil.login(user.getId());
        String token = StpUtil.getTokenValue();
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("user", toUserVO(user));
        return Result.ok(data);
    }

    /**
     * 忘记密码：验证码校验通过后将密码重置为 123456。
     */
    @Override
    public Result<Object> forgotPassword(ForgotPasswordDTO dto) {
        String phone = StrUtil.trimToEmpty(dto.getPhone());
        String code = StrUtil.trimToEmpty(dto.getCode());
        String codeKey = CODE_KEY + phone;
        String cachedCode = stringRedisTemplate.opsForValue().get(codeKey);
        if (cachedCode == null) {
            return Result.fail("验证码已过期");
        }
        if (!StrUtil.equals(cachedCode, code)) {
            return Result.fail("验证码错误");
        }
        User user = lambdaQuery().eq(User::getPhone, phone).one();
        if (user == null) {
            return Result.error(404, "用户不存在");
        }
        user.setPassword(hashPassword(phone, defaultInitialPassword()));
        user.setUpdateTime(LocalDateTime.now());
        updateById(user);
        stringRedisTemplate.delete(codeKey);
        return Result.ok("密码已重置为123456");
    }

    /**
     * 已登录用户修改密码（校验旧密码，新旧密码不可相同）。
     */
    @Override
    public Result<Object> changePassword(ChangePasswordDTO dto) {
        Long uid = StpUtil.getLoginIdAsLong();
        User user = getById(uid);
        if (user == null) {
            return Result.error(404, "用户不存在");
        }
        String oldPassword = StrUtil.trimToEmpty(dto.getOldPassword());
        String newPassword = StrUtil.trimToEmpty(dto.getNewPassword());
        if (StrUtil.equals(oldPassword, newPassword)) {
            return Result.fail("新密码不能与旧密码相同");
        }
        String oldHash = hashPassword(user.getPhone(), oldPassword);
        if (!StrUtil.equals(user.getPassword(), oldHash)) {
            return Result.fail("旧密码错误");
        }
        user.setPassword(hashPassword(user.getPhone(), newPassword));
        user.setUpdateTime(LocalDateTime.now());
        updateById(user);
        return Result.ok("密码修改成功");
    }

    private static String hashPassword(String phone, String plainPassword) {
        return DigestUtil.sha256Hex(StrUtil.blankToDefault(plainPassword, "") + ":" + StrUtil.blankToDefault(phone, ""));
    }

    private static String defaultInitialPassword() {
        return "123456";
    }

    /**
     * 查询当前登录用户基础信息。
     */
    @Override
    public Result<Object> info() {
        long uid = Long.parseLong(String.valueOf(StpUtil.getLoginId()));
        User user = getById(uid);
        if (user == null) return Result.error(404, "用户不存在");
        Map<String, Object> data = new HashMap<>();
        data.put("user", toUserVO(user));
        return Result.ok(data);
    }

    /**
     * 查询指定用户公开主页信息（含是否已关注）。
     */
    @Override
    public Result<Object> profile(Long userId) {
        if (userId == null || userId <= 0) return Result.error(400, "参数错误");
        User user = getById(userId);
        if (user == null || (user.getIsDeleted() != null && user.getIsDeleted() == 1)) {
            return Result.error(404, "用户不存在");
        }
        Long viewerId = null;
        try {
            if (StpUtil.isLogin()) viewerId = StpUtil.getLoginIdAsLong();
        } catch (Exception ignored) {
        }
        boolean isFollowing = false;
        if (viewerId != null && !viewerId.equals(userId)) {
            isFollowing = followMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<com.blog.entity.Follow>()
                    .eq(com.blog.entity.Follow::getUserId, viewerId)
                    .eq(com.blog.entity.Follow::getFollowUserId, userId)
                    .eq(com.blog.entity.Follow::getIsDeleted, 0)) > 0;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("user", toUserVO(user));
        data.put("isFollowing", isFollowing);
        data.put("isSelf", viewerId != null && viewerId.equals(userId));
        return Result.ok(data);
    }

    /**
     * 更新当前用户资料并回传最新信息。
     */
    @Override
    public Result<Object> updateInfo(UserUpdateDTO dto) {
        long uid = StpUtil.getLoginIdAsLong();
        User user = getById(uid);
        if (user == null) return Result.error(404, "用户不存在");

        if (dto.getNickname() != null) user.setNickname(StrUtil.sub(dto.getNickname(), 0, 20));
        if (dto.getAvatar() != null) user.setAvatar(StrUtil.sub(dto.getAvatar(), 0, 300));
        if (dto.getIntro() != null) user.setIntro(StrUtil.sub(dto.getIntro(), 0, 80));
        user.setUpdateTime(LocalDateTime.now());
        updateById(user);
        invalidateHotAuthorsCache();

        Map<String, Object> data = new HashMap<>();
        data.put("user", toUserVO(user));
        return Result.ok(data);
    }

    /**
     * 查询成为 VIP 可使用的优惠券与价格信息。
     */
    @Override
    public Result<Object> vipOptions() {
        Long uid = StpUtil.getLoginIdAsLong();
        User user = getById(uid);
        if (user == null) return Result.error(404, "用户不存在");

        List<VipCouponOptionVO> coupons = loadVipCoupons(uid);
        Map<String, Object> data = new HashMap<>();
        data.put("isVip", Boolean.TRUE.equals(user.getVipStatus()));
        data.put("basePrice", VIP_PRICE);
        data.put("coupons", coupons);
        return Result.ok(data);
    }

    /**
     * 支付并升级为 VIP（模拟支付成功，可选使用优惠券）。
     */
    @Override
    public Result<Object> upgradeVip(VipUpgradeDTO dto) {
        Long uid = StpUtil.getLoginIdAsLong();
        User user = getById(uid);
        if (user == null) return Result.error(404, "用户不存在");
        if (Boolean.TRUE.equals(user.getVipStatus())) {
            Map<String, Object> data = new HashMap<>();
            data.put("paidAmount", BigDecimal.ZERO);
            data.put("discountAmount", BigDecimal.ZERO);
            data.put("couponApplied", false);
            data.put("user", toUserVO(user));
            return Result.of(0, "您已经是VIP", data);
        }

        Long selectedVoucherId = dto == null ? null : dto.getVoucherId();
        BigDecimal discountAmount = BigDecimal.ZERO;
        boolean couponApplied = false;
        if (selectedVoucherId != null) {
            List<VipCouponOptionVO> coupons = loadVipCoupons(uid);
            VipCouponOptionVO selected = coupons.stream()
                    .filter(c -> Objects.equals(c.getVoucherId(), selectedVoucherId))
                    .findFirst()
                    .orElse(null);
            if (selected == null) {
                return Result.error(400, "优惠券不可用");
            }
            discountAmount = safeMoney(selected.getDiscountAmount());
            int consumed = voucherOrderMapper.consumeOneByUserAndVoucher(uid, selectedVoucherId);
            if (consumed <= 0) {
                return Result.error(400, "优惠券已失效或已被使用");
            }
            couponApplied = true;
        }

        BigDecimal paidAmount = VIP_PRICE.subtract(discountAmount).max(BigDecimal.ZERO);
        user.setVipStatus(true);
        user.setUpdateTime(LocalDateTime.now());
        updateById(user);

        Map<String, Object> data = new HashMap<>();
        data.put("paidAmount", paidAmount);
        data.put("discountAmount", discountAmount);
        data.put("couponApplied", couponApplied);
        data.put("user", toUserVO(user));
        return Result.ok(data);
    }

    @Override
    public Result<Object> followingList(Long userId, Long page, Long size) {
        return relationList(userId, page, size, true);
    }

    @Override
    public Result<Object> fansList(Long userId, Long page, Long size) {
        return relationList(userId, page, size, false);
    }

    /**
     * 将数据库用户对象转换为前端使用的视图对象。
     */
    private UserVO toUserVO(User u) {
        Integer likeCount = articleMapper.sumLikeCountByUserId(u.getId());
        Integer followCount = followMapper.countFollowingByUserId(u.getId());
        Integer fansCount = followMapper.countFansByUserId(u.getId());

        UserVO vo = new UserVO();
        vo.setUserId(u.getId());
        vo.setNickname(u.getNickname());
        vo.setAvatar(u.getAvatar());
        vo.setIntro(u.getIntro() == null ? "" : u.getIntro());
        vo.setVipStatus(Boolean.TRUE.equals(u.getVipStatus()));
        vo.setLikeCount(likeCount == null ? 0 : likeCount);
        vo.setFollowCount(followCount == null ? 0 : followCount);
        vo.setFansCount(fansCount == null ? 0 : fansCount);
        return vo;
    }

    /**
     * 加载用户可用于 VIP 升级的优惠券列表。
     */
    private List<VipCouponOptionVO> loadVipCoupons(Long userId) {
        List<Long> voucherIds = voucherOrderMapper.listVoucherIdsByUserId(userId);
        if (voucherIds == null || voucherIds.isEmpty()) {
            return List.of();
        }
        List<SeckillVoucher> vouchers = seckillVoucherMapper.listByVoucherIds(voucherIds);
        if (vouchers == null || vouchers.isEmpty()) {
            return List.of();
        }
        List<VipCouponOptionVO> out = new ArrayList<>();
        for (SeckillVoucher voucher : vouchers) {
            BigDecimal discount = calcDiscount(voucher);
            if (discount.compareTo(BigDecimal.ZERO) <= 0) continue;
            VipCouponOptionVO vo = new VipCouponOptionVO();
            vo.setVoucherId(voucher.getVoucherId());
            vo.setTitle(StrUtil.blankToDefault(voucher.getTitle(), "优惠券"));
            vo.setDesc(StrUtil.blankToDefault(voucher.getCouponDesc(), "可用于VIP支付"));
            vo.setDiscountAmount(discount);
            out.add(vo);
        }
        return out;
    }

    /**
     * 计算优惠券可抵扣金额。
     */
    private BigDecimal calcDiscount(SeckillVoucher voucher) {
        BigDecimal original = safeMoney(voucher.getOriginalPrice());
        BigDecimal price = safeMoney(voucher.getPrice());
        BigDecimal byDiff = original.subtract(price);
        BigDecimal discount = byDiff.compareTo(BigDecimal.ZERO) > 0 ? byDiff : price;
        return discount.max(BigDecimal.ZERO);
    }

    private BigDecimal safeMoney(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private Result<Object> relationList(Long userId, Long page, Long size, boolean followingMode) {
        if (userId == null || userId <= 0) return Result.error(400, "参数错误");
        User user = getById(userId);
        if (user == null || (user.getIsDeleted() != null && user.getIsDeleted() == 1)) {
            return Result.error(404, "用户不存在");
        }

        long p = page == null ? 1 : Math.max(1, page);
        long s = size == null ? 20 : Math.max(1, Math.min(50, size));
        Long viewerId = null;
        try {
            if (StpUtil.isLogin()) viewerId = StpUtil.getLoginIdAsLong();
        } catch (Exception ignored) {
        }

        List<Follow> all = followMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Follow>()
                .eq(followingMode ? Follow::getUserId : Follow::getFollowUserId, userId)
                .eq(Follow::getIsDeleted, 0)
                .orderByDesc(Follow::getCreateTime));
        int total = all.size();
        int start = (int) ((p - 1) * s);
        int end = Math.min(total, start + (int) s);
        if (start >= total) {
            Map<String, Object> data = new HashMap<>();
            data.put("page", p);
            data.put("size", s);
            data.put("total", total);
            data.put("hasMore", false);
            data.put("list", List.of());
            return Result.ok(data);
        }

        List<Long> ids = all.subList(start, end).stream()
                .map(f -> followingMode ? f.getFollowUserId() : f.getUserId())
                .filter(Objects::nonNull)
                .toList();
        Map<Long, User> map = new HashMap<>();
        listByIds(ids).forEach(u -> map.put(u.getId(), u));

        List<Long> viewerFollowing = Collections.emptyList();
        if (viewerId != null) {
            viewerFollowing = followMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Follow>()
                            .eq(Follow::getUserId, viewerId)
                            .eq(Follow::getIsDeleted, 0))
                    .stream().map(Follow::getFollowUserId).filter(Objects::nonNull).toList();
        }
        final Long finalViewerId = viewerId;
        final List<Long> finalViewerFollowing = viewerFollowing;
        List<FollowUserVO> list = ids.stream().map(map::get).filter(Objects::nonNull).map(u -> {
            FollowUserVO vo = new FollowUserVO();
            vo.setUserId(u.getId());
            vo.setNickname(u.getNickname());
            vo.setAvatar(u.getAvatar());
            vo.setIntro(StrUtil.blankToDefault(u.getIntro(), ""));
            vo.setVipStatus(Boolean.TRUE.equals(u.getVipStatus()));
            boolean isSelf = finalViewerId != null && Objects.equals(finalViewerId, u.getId());
            vo.setFollowing(!isSelf && finalViewerFollowing.contains(u.getId()));
            return vo;
        }).toList();

        Map<String, Object> data = new HashMap<>();
        data.put("page", p);
        data.put("size", s);
        data.put("total", total);
        data.put("hasMore", p * s < total);
        data.put("list", list);
        return Result.ok(data);
    }

    /**
     * 失效热门作者榜缓存（作者昵称/头像/简介/VIP变更后触发）。
     */
    private void invalidateHotAuthorsCache() {
        Set<String> keys = stringRedisTemplate.keys(CACHE_HOT_AUTHORS + "*");
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
        }
    }

}

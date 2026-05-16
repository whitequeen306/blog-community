package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.blog.dto.Result;
import com.blog.dto.vo.SeckillVO;
import com.blog.entity.SeckillVoucher;
import com.blog.mq.MqMessageSender;
import com.blog.mq.dto.SeckillOrderMessage;
import com.blog.service.SeckillService;
import com.blog.utils.RedisIdWorker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.blog.mapper.SeckillVoucherMapper;
import com.blog.mapper.VoucherOrderMapper;

import static com.blog.constants.RedisKeyConstants.SECKILL_BEGIN;
import static com.blog.constants.RedisKeyConstants.SECKILL_END;
import static com.blog.constants.RedisKeyConstants.SECKILL_STOCK;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeckillServiceImpl implements SeckillService {
    private static final long STARTUP_WINDOW_MINUTES = 5L;

    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("lua/seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    private final SeckillVoucherMapper seckillVoucherMapper;
    private final VoucherOrderMapper voucherOrderMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final RedisIdWorker redisIdWorker;
    private final MqMessageSender mqMessageSender;

    @jakarta.annotation.PostConstruct
    public void init() {
        resetVoucherWindowAtStartup();
    }

    @Override
    public Result<Object> list() {
        List<SeckillVoucher> rows = listActiveVouchers();
        List<SeckillVO> list = rows.stream().map(this::toVO).toList();
        Long viewerId = null;
        try {
            if (StpUtil.isLogin()) {
                viewerId = StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // guest
        }
        if (viewerId != null) {
            Set<Long> purchasedVoucherIds = voucherOrderMapper.listVoucherIdsByUserId(viewerId)
                    .stream()
                    .collect(Collectors.toSet());
            list.forEach(v -> v.setPurchased(purchasedVoucherIds.contains(v.getVoucherId())));
        } else {
            list.forEach(v -> v.setPurchased(false));
        }
        rows.forEach(this::cacheVoucherMeta);
        Map<String, Object> data = new HashMap<>();
        data.put("list", list);
        return Result.ok(data);
    }

    @Override
    public Result<Object> execute(Long voucherId) {
        Long userId = StpUtil.getLoginIdAsLong();
        SeckillVoucher voucher = seckillVoucherMapper.selectOne(new LambdaQueryWrapper<SeckillVoucher>()
                .eq(SeckillVoucher::getVoucherId, voucherId)
                .eq(SeckillVoucher::getIsDeleted, 0)
                .last("LIMIT 1"));
        if (voucher == null) {
            return Result.fail("秒杀券不存在");
        }
        cacheVoucherMeta(voucher);

        long orderId = redisIdWorker.nextId("seckill:order");
        Long code = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                List.of(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId),
                String.valueOf(System.currentTimeMillis()));
        long r = code == null ? -1 : code;
        if (r == 0) {
            mqMessageSender.sendSeckillOrder(new SeckillOrderMessage(orderId, userId, voucherId));
            Map<String, Object> data = new HashMap<>();
            data.put("orderId", orderId);
            return Result.ok(data);
        }
        return Result.fail(luaResultMessage(r));
    }

    private static String luaResultMessage(long r) {
        return switch ((int) r) {
            case 1 -> "库存不足";
            case 2 -> "每人限购1张";
            case 3 -> "不在秒杀时间内";
            case 4 -> "秒杀信息未初始化";
            default -> "抢购失败，请稍后重试";
        };
    }

    private SeckillVO toVO(SeckillVoucher v) {
        SeckillVO vo = new SeckillVO();
        vo.setVoucherId(v.getVoucherId());
        vo.setStock(v.getStock());
        vo.setTitle((v.getTitle() == null || v.getTitle().isBlank()) ? ("限时优惠券" + v.getVoucherId()) : v.getTitle());
        vo.setDesc((v.getCouponDesc() == null || v.getCouponDesc().isBlank()) ? "限时秒杀活动券" : v.getCouponDesc());
        vo.setPrice(v.getPrice());
        vo.setOriginalPrice(v.getOriginalPrice());
        vo.setCoverUrl(v.getCoverUrl() == null ? "" : v.getCoverUrl());
        vo.setBeginAt(toMillis(v.getBeginTime()));
        vo.setEndsAt(toMillis(v.getEndTime()));
        vo.setPurchased(false);
        return vo;
    }

    private long toMillis(LocalDateTime t) {
        if (t == null) {
            return 0;
        }
        return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private void cacheVoucherMeta(SeckillVoucher v) {
        String stockKey = SECKILL_STOCK + v.getVoucherId();
        String beginKey = SECKILL_BEGIN + v.getVoucherId();
        String endKey = SECKILL_END + v.getVoucherId();
        if (v.getStock() != null) {
            stringRedisTemplate.opsForValue().setIfAbsent(stockKey, String.valueOf(v.getStock()));
        }
        if (v.getBeginTime() != null) {
            stringRedisTemplate.opsForValue().set(beginKey, String.valueOf(toMillis(v.getBeginTime())));
        }
        if (v.getEndTime() != null) {
            stringRedisTemplate.opsForValue().set(endKey, String.valueOf(toMillis(v.getEndTime())));
        }
    }

    private List<SeckillVoucher> listActiveVouchers() {
        return seckillVoucherMapper.selectList(new LambdaQueryWrapper<SeckillVoucher>()
                .eq(SeckillVoucher::getIsDeleted, 0)
                .orderByAsc(SeckillVoucher::getBeginTime));
    }

    private void resetVoucherWindowAtStartup() {
        LocalDateTime beginTime = LocalDateTime.now().withNano(0);
        LocalDateTime endTime = beginTime.plusMinutes(STARTUP_WINDOW_MINUTES);
        int updated = seckillVoucherMapper.resetAllTimeWindow(beginTime, endTime);
        List<SeckillVoucher> vouchers = listActiveVouchers();
        for (SeckillVoucher voucher : vouchers) {
            voucher.setBeginTime(beginTime);
            voucher.setEndTime(endTime);
            cacheVoucherMeta(voucher);
        }
        log.info("启动重置秒杀券时间窗: begin={}, end={}, updated={}", beginTime, endTime, updated);
    }
}

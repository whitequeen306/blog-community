package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.blog.dto.Result;
import com.blog.dto.vo.SeckillVO;
import com.blog.entity.SeckillVoucher;
import com.blog.entity.VoucherOrder;
import com.blog.mapper.SeckillVoucherMapper;
import com.blog.mapper.VoucherOrderMapper;
import com.blog.service.SeckillService;
import com.blog.utils.RedisIdWorker;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.blog.constants.RedisKeyConstants.SECKILL_BEGIN;
import static com.blog.constants.RedisKeyConstants.SECKILL_END;
import static com.blog.constants.RedisKeyConstants.SECKILL_STOCK;
import static com.blog.constants.RedisKeyConstants.STREAM_SECKILL_ORDERS;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeckillServiceImpl implements SeckillService {
    private static final String GROUP_NAME = "g1";
    private static final String CONSUMER_NAME = "c1";
    private static final ExecutorService ORDER_EXECUTOR = Executors.newSingleThreadExecutor();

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
    private final TransactionTemplate transactionTemplate;
    private final RedissonClient redissonClient;

    /**
     * 启动后初始化 Stream 消费组并启动异步下单线程。
     */
    @PostConstruct
    public void init() {
        initStreamGroup();
        ORDER_EXECUTOR.submit(new VoucherOrderHandler());
    }

    /**
     * 查询秒杀券列表并同步基础元数据到 Redis。
     */
    @Override
    public Result<Object> list() {
        List<SeckillVoucher> rows = seckillVoucherMapper.selectList(new LambdaQueryWrapper<SeckillVoucher>()
                .eq(SeckillVoucher::getIsDeleted, 0)
                .orderByAsc(SeckillVoucher::getBeginTime));
        List<SeckillVO> list = rows.stream().map(this::toVO).toList();
        Long viewerId = null;
        try {
            if (StpUtil.isLogin()) viewerId = StpUtil.getLoginIdAsLong();
        } catch (Exception ignored) {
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

    /**
     * 执行秒杀：通过 Lua 脚本原子校验库存、去重与时间窗口。
     */
    @Override
    public Result<Object> execute(Long voucherId) {
        Long userId = StpUtil.getLoginIdAsLong();
        SeckillVoucher voucher = seckillVoucherMapper.selectOne(new LambdaQueryWrapper<SeckillVoucher>()
                .eq(SeckillVoucher::getVoucherId, voucherId)
                .eq(SeckillVoucher::getIsDeleted, 0)
                .last("LIMIT 1"));
        if (voucher == null) return Result.fail("秒杀券不存在");
        cacheVoucherMeta(voucher);

        long orderId = redisIdWorker.nextId("seckill:order");
        Long code = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                List.of(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId),
                String.valueOf(System.currentTimeMillis())
        );
        long r = code == null ? -1 : code;
        if (r == 1) return Result.fail("库存不足");
        if (r == 2) return Result.fail("每人限购1张");
        if (r == 3) return Result.fail("不在秒杀时间内");
        if (r == 4) return Result.fail("秒杀信息未初始化");
        if (r != 0) return Result.fail("抢购失败，请稍后重试");

        Map<String, Object> data = new HashMap<>();
        data.put("orderId", orderId);
        return Result.ok(data);
    }

    /**
     * 将秒杀券实体转换为前端展示 VO。
     */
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

    /**
     * 转换为毫秒时间戳。
     */
    private long toMillis(LocalDateTime t) {
        if (t == null) return 0;
        return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /**
     * 缓存秒杀券库存和时间窗口元数据。
     */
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

    /**
     * 初始化 Redis Stream 消费组，兼容组已存在与并发创建。
     */
    private void initStreamGroup() {
        try {
            stringRedisTemplate.opsForStream().createGroup(STREAM_SECKILL_ORDERS, ReadOffset.latest(), GROUP_NAME);
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || !msg.contains("BUSYGROUP")) {
                try {
                    stringRedisTemplate.opsForStream().add(STREAM_SECKILL_ORDERS, Map.of("init", "1"));
                    stringRedisTemplate.opsForStream().createGroup(STREAM_SECKILL_ORDERS, ReadOffset.latest(), GROUP_NAME);
                } catch (Exception ignore) {
                    // ignore create group race
                }
            }
        }
    }

    private class VoucherOrderHandler implements Runnable {
        /**
         * 循环消费订单流并确认消息。
         */
        @Override
        public void run() {
            while (true) {
                try {
                    List<MapRecord<String, Object, Object>> messages = stringRedisTemplate.opsForStream().read(
                            Consumer.from(GROUP_NAME, CONSUMER_NAME),
                            StreamReadOptions.empty().count(1).block(Duration.ofSeconds(2)),
                            StreamOffset.create(STREAM_SECKILL_ORDERS, ReadOffset.lastConsumed())
                    );
                    if (messages == null || messages.isEmpty()) {
                        continue;
                    }
                    for (MapRecord<String, Object, Object> msg : messages) {
                        VoucherOrder order = parse(msg);
                        if (order != null) {
                            createVoucherOrder(order);
                        }
                        stringRedisTemplate.opsForStream().acknowledge(STREAM_SECKILL_ORDERS, GROUP_NAME, msg.getId());
                    }
                } catch (Exception e) {
                    log.error("处理秒杀订单流异常", e);
                    handlePendingList();
                }
            }
        }

        /**
         * 处理 pending-list 中未确认消息。
         */
        private void handlePendingList() {
            while (true) {
                try {
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from(GROUP_NAME, CONSUMER_NAME),
                            StreamReadOptions.empty().count(10),
                            StreamOffset.create(STREAM_SECKILL_ORDERS, ReadOffset.from("0"))
                    );
                    if (list == null || list.isEmpty()) {
                        break;
                    }
                    for (MapRecord<String, Object, Object> msg : list) {
                        VoucherOrder order = parse(msg);
                        if (order != null) {
                            createVoucherOrder(order);
                        }
                        stringRedisTemplate.opsForStream().acknowledge(STREAM_SECKILL_ORDERS, GROUP_NAME, msg.getId());
                    }
                } catch (Exception e) {
                    log.error("处理秒杀pending-list异常", e);
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
    }

    /**
     * 将 Stream 消息解析为订单对象。
     */
    private VoucherOrder parse(MapRecord<String, Object, Object> msg) {
        try {
            Map<Object, Object> v = msg.getValue();
            Long orderId = Long.valueOf(Objects.requireNonNull(v.get("orderId")).toString());
            Long userId = Long.valueOf(Objects.requireNonNull(v.get("userId")).toString());
            Long voucherId = Long.valueOf(Objects.requireNonNull(v.get("voucherId")).toString());
            VoucherOrder order = new VoucherOrder();
            order.setId(orderId);
            order.setUserId(userId);
            order.setVoucherId(voucherId);
            order.setCreateTime(LocalDateTime.now());
            order.setIsDeleted(0);
            return order;
        } catch (Exception e) {
            log.error("解析秒杀消息失败, msg={}", msg, e);
            return null;
        }
    }

    /**
     * 创建秒杀订单（分布式锁 + 事务保障幂等与扣减）。
     */
    private void createVoucherOrder(VoucherOrder order) {
        String lockKey = "lock:seckill:order:" + order.getUserId();
        RLock lock = redissonClient.getLock(lockKey);
        boolean locked = false;
        try {
            locked = lock.tryLock(1, 5, TimeUnit.SECONDS);
            if (!locked) {
                log.warn("秒杀下单加锁失败, userId={}", order.getUserId());
                return;
            }
            transactionTemplate.executeWithoutResult(status -> {
                int count = voucherOrderMapper.countByUserAndVoucher(order.getUserId(), order.getVoucherId());
                if (count > 0) return;
                int ok = seckillVoucherMapper.decreaseStock(order.getVoucherId());
                if (ok <= 0) return;
                voucherOrderMapper.insert(order);
            });
        } catch (Exception e) {
            log.error("异步创建秒杀订单失败, order={}", order, e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}

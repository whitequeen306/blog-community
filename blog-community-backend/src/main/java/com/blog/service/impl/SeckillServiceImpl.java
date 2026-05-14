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
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.RedissonShutdownException;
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
    private static final long STARTUP_WINDOW_MINUTES = 5L;
    private static final ExecutorService ORDER_EXECUTOR = Executors.newSingleThreadExecutor();
    /** 为 true 时 Stream 消费线程继续跑；应用关闭前置 false 并停线程，避免 Redisson 已 shutdown 仍读 Stream。 */
    private volatile boolean seckillConsumerRunning = true;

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

    @PostConstruct
    public void init() {
        resetVoucherWindowAtStartup();
        initStreamGroup();
        ORDER_EXECUTOR.submit(new VoucherOrderHandler());
    }

    @PreDestroy
    public void shutdownOrderConsumer() {
        seckillConsumerRunning = false;
        ORDER_EXECUTOR.shutdown();
        try {
            if (!ORDER_EXECUTOR.awaitTermination(5, TimeUnit.SECONDS)) {
                ORDER_EXECUTOR.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ORDER_EXECUTOR.shutdownNow();
        }
    }

    private static boolean isRedisShutdown(Throwable e) {
        while (e != null) {
            if (e instanceof RedissonShutdownException) {
                return true;
            }
            String msg = e.getMessage();
            if (msg != null && msg.contains("Redisson is shutdown")) {
                return true;
            }
            e = e.getCause();
        }
        return false;
    }

    @Override
    public Result<Object> list() {
        List<SeckillVoucher> rows = listActiveVouchers();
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
        if (r == 0) {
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
        if (t == null) return 0;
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

    /**
     * 统一从订单 Stream 读一批：offset 用 lastConsumed=追新；from("0")=pending 中未 ack。
     */
    private List<MapRecord<String, Object, Object>> readStreamBatch(ReadOffset offset, int count, Duration block) {
        StreamReadOptions opts = block == null
                ? StreamReadOptions.empty().count(count)
                : StreamReadOptions.empty().count(count).block(block);
        return stringRedisTemplate.opsForStream().read(
                Consumer.from(GROUP_NAME, CONSUMER_NAME),
                opts,
                StreamOffset.create(STREAM_SECKILL_ORDERS, offset));
    }

    /**
     * 解析消息、落库、成功则 ack；失败不 ack，留给 pending 或下次重试。
     */
    private void processStreamRecords(List<MapRecord<String, Object, Object>> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        for (MapRecord<String, Object, Object> msg : records) {
            VoucherOrder order = parse(msg);
            boolean ok = order != null && createVoucherOrder(order);
            if (ok) {
                stringRedisTemplate.opsForStream().acknowledge(STREAM_SECKILL_ORDERS, GROUP_NAME, msg.getId());
            } else {
                log.warn("秒杀消息未确认，将重试, msgId={}", msg.getId());
            }
        }
    }

    /**
     * 后台单线程：阻塞读新消息；异常则扫一轮 pending 再回主循环。
     */
    private class VoucherOrderHandler implements Runnable {
        @Override
        public void run() {
            while (seckillConsumerRunning) {
                try {
                    List<MapRecord<String, Object, Object>> messages = readStreamBatch(
                            ReadOffset.lastConsumed(), 1, Duration.ofSeconds(2));
                    processStreamRecords(messages);
                } catch (Exception e) {
                    if (isRedisShutdown(e)) {
                        log.info("秒杀 Stream 消费退出（Redis/Redisson 已关闭）");
                        return;
                    }
                    log.error("处理秒杀订单流异常", e);
                    drainPendingLoop();
                }
            }
        }

        /** 主路径异常时：反复读 pending 直到读空或再异常，给滞留消息一次消费机会。 */
        private void drainPendingLoop() {
            while (seckillConsumerRunning) {
                try {
                    List<MapRecord<String, Object, Object>> pending = readStreamBatch(ReadOffset.from("0"), 10, null);
                    if (pending == null || pending.isEmpty()) {
                        break;
                    }
                    processStreamRecords(pending);
                } catch (Exception e) {
                    if (isRedisShutdown(e)) {
                        return;
                    }
                    log.error("处理秒杀 pending 异常", e);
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

    private boolean createVoucherOrder(VoucherOrder order) {
        String lockKey = "lock:seckill:order:" + order.getUserId();
        RLock lock = redissonClient.getLock(lockKey);
        boolean locked = false;
        try {
            locked = lock.tryLock(1, 5, TimeUnit.SECONDS);
            if (!locked) {
                log.warn("秒杀下单加锁失败, userId={}", order.getUserId());
                return false;
            }
            Boolean done = transactionTemplate.execute(status -> {
                int count = voucherOrderMapper.countByUserAndVoucher(order.getUserId(), order.getVoucherId());
                if (count > 0) return true;
                int ok = seckillVoucherMapper.decreaseStock(order.getVoucherId());
                if (ok <= 0) return false;
                return voucherOrderMapper.insert(order) > 0;
            });
            return Boolean.TRUE.equals(done);
        } catch (Exception e) {
            log.error("异步创建秒杀订单失败, order={}", order, e);
            return false;
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}

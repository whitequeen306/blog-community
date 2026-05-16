package com.blog.service.impl;

import com.blog.entity.VoucherOrder;
import com.blog.mapper.SeckillVoucherMapper;
import com.blog.mapper.VoucherOrderMapper;
import com.blog.mq.dto.SeckillOrderMessage;
import com.blog.service.SeckillOrderProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeckillOrderProcessorImpl implements SeckillOrderProcessor {

    private final SeckillVoucherMapper seckillVoucherMapper;
    private final VoucherOrderMapper voucherOrderMapper;
    private final TransactionTemplate transactionTemplate;
    private final RedissonClient redissonClient;

    @Override
    public boolean processOrder(SeckillOrderMessage message) {
        VoucherOrder order = new VoucherOrder();
        order.setId(message.getOrderId());
        order.setUserId(message.getUserId());
        order.setVoucherId(message.getVoucherId());
        order.setCreateTime(LocalDateTime.now());
        order.setIsDeleted(0);
        return createVoucherOrder(order);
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
                if (count > 0) {
                    return true;
                }
                int ok = seckillVoucherMapper.decreaseStock(order.getVoucherId());
                if (ok <= 0) {
                    return false;
                }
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

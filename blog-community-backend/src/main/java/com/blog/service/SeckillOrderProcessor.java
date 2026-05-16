package com.blog.service;

import com.blog.mq.dto.SeckillOrderMessage;

public interface SeckillOrderProcessor {
    boolean processOrder(SeckillOrderMessage message);
}

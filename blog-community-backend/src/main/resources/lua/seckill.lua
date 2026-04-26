--校验时间窗，校验一人一单，扣减库存，投递下单消息
local voucherId = ARGV[1]
local userId = ARGV[2]
local orderId = ARGV[3]
local nowMillis = tonumber(ARGV[4])

local stockKey = 'seckill:stock:' .. voucherId
local userKey = 'seckill:user:' .. voucherId
local beginKey = 'seckill:begin:' .. voucherId
local endKey = 'seckill:end:' .. voucherId

local beginAt = tonumber(redis.call('GET', beginKey))
local endAt = tonumber(redis.call('GET', endKey))
if (not beginAt) or (not endAt) then
    return 4
end
if nowMillis < beginAt or nowMillis > endAt then
    return 3
end

local stock = tonumber(redis.call('GET', stockKey))
if (not stock) or stock <= 0 then
    return 1
end
if redis.call('SISMEMBER', userKey, userId) == 1 then
    return 2
end

redis.call('INCRBY', stockKey, -1)
redis.call('SADD', userKey, userId)
redis.call('XADD', 'stream:seckill:orders', '*',
        'userId', userId,
        'voucherId', voucherId,
        'orderId', orderId)
return 0

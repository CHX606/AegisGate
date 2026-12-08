-- KEYS: stock, buyers set, reservation owners hash, pending ZSET.
-- ARGV: user ID, order ID, timestamp ms, pending member voucher:user:order.
if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then return -1 end
local stock = tonumber(redis.call('GET', KEYS[1]) or '-1')
if stock <= 0 then return -2 end
redis.call('DECR', KEYS[1])
redis.call('SADD', KEYS[2], ARGV[1])
redis.call('HSET', KEYS[3], ARGV[1], ARGV[2])
redis.call('ZADD', KEYS[4], ARGV[3], ARGV[4])
return 0

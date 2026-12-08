-- KEYS: balance, reservation hash, billing stream, recovery deadline ZSET.
-- ARGV: billing JSON, actual units, pending member, settled retention seconds.
-- No refund is performed independently of the durable billing event.
local function compatible(key, expected)
    local kind = redis.call('TYPE', key).ok
    return kind == 'none' or kind == expected
end

if not compatible(KEYS[2], 'hash') or not compatible(KEYS[3], 'stream')
    or not compatible(KEYS[4], 'zset') then
    return redis.error_reply('settlement key type mismatch')
end
local state = redis.call('HGET', KEYS[2], 'state')
if state == 'settled' then return 1 end
if state ~= 'reserved' then return -1 end
local used = tonumber(ARGV[2])
local reserved = tonumber(redis.call('HGET', KEYS[2], 'amount'))
local balance = tonumber(redis.call('GET', KEYS[1]))
if not used or used < 0 or used > 9000000000000 or used ~= math.floor(used)
    or not reserved or not balance then
    return redis.error_reply('invalid settlement balance or amount')
end
redis.call('XADD', KEYS[3], '*', 'payload', ARGV[1])
redis.call('INCRBY', KEYS[1], reserved - used)
redis.call('HSET', KEYS[2], 'state', 'settled', 'charged', used)
redis.call('EXPIRE', KEYS[2], tonumber(ARGV[4]))
redis.call('ZREM', KEYS[4], ARGV[3])
return 0

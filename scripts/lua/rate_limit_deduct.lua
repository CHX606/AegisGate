-- KEYS: sliding window, balance, reservation hash, recovery deadline ZSET.
-- ARGV: window ms, max requests, reserved units, request ID, maximum lease ms,
--       recovery billing JSON, pending member (tenantId:requestId).
-- Single Redis instance only: the recovery index is shared across tenants.
local function compatible(key, expected)
    local kind = redis.call('TYPE', key).ok
    return kind == 'none' or kind == expected
end

local window = tonumber(ARGV[1])
local limit = tonumber(ARGV[2])
local amount = tonumber(ARGV[3])
local lease = tonumber(ARGV[5])
if not window or not limit or not amount or not lease then
    return redis.error_reply('invalid reservation arguments')
end
if window <= 0 or limit <= 0 or amount <= 0 or amount ~= math.floor(amount) then
    return redis.error_reply('invalid reservation limits')
end
if not compatible(KEYS[1], 'zset') or not compatible(KEYS[3], 'hash')
    or not compatible(KEYS[4], 'zset') then
    return redis.error_reply('reservation key type mismatch')
end
if redis.call('EXISTS', KEYS[3]) == 1 then return -3 end
local balance = tonumber(redis.call('GET', KEYS[2]))
if not balance then return -4 end
local clock = redis.call('TIME')
local now = tonumber(clock[1]) * 1000 + math.floor(tonumber(clock[2]) / 1000)
redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - window)
if redis.call('ZCARD', KEYS[1]) >= limit then return -1 end
if balance < amount then return -2 end
redis.call('HSET', KEYS[3], 'state', 'reserved', 'amount', ARGV[3],
    'recoveryEvent', ARGV[6], 'createdAt', now)
redis.call('ZADD', KEYS[4], now + lease, ARGV[7])
redis.call('DECRBY', KEYS[2], amount)
redis.call('ZADD', KEYS[1], now, ARGV[4])
redis.call('PEXPIRE', KEYS[1], window + 1000)
return 0

-- Only bootstrap a never-initialized live balance. A missing initialized balance
-- is an operational error: a stale asynchronous MySQL snapshot cannot restore it.
if redis.call('EXISTS', KEYS[1]) == 1 then return 0 end
if redis.call('EXISTS', KEYS[2]) == 1 then return -1 end
local balance = tonumber(ARGV[1])
if not balance or balance ~= math.floor(balance) or math.abs(balance) > 9000000000000000 then
    return redis.error_reply('invalid account balance')
end
redis.call('SET', KEYS[1], ARGV[1])
redis.call('SET', KEYS[2], '1')
return 0

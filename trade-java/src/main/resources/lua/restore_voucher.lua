-- Owner comparison makes compensation idempotent across delivery and crash retries.
-- ARGV: user ID, order ID, pending member, keep buyer (1 for CLOSED orders).
if redis.call('HGET', KEYS[3], ARGV[1]) ~= ARGV[2] then return 0 end
if redis.call('EXISTS', KEYS[1]) == 0 then
  return redis.error_reply('voucher stock missing; reconciliation required')
end
redis.call('INCR', KEYS[1])
redis.call('HDEL', KEYS[3], ARGV[1])
redis.call('ZREM', KEYS[4], ARGV[3])
if ARGV[4] == '0' then redis.call('SREM', KEYS[2], ARGV[1]) end
return 1

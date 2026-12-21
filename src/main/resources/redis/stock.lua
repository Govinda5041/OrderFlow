-- KEYS[1] is the decision for one order. Remaining keys hold available units.
-- ARGV[1] is the incoming stage. ARGV[i] is the quantity for KEYS[i], i >= 2.
local decision = redis.call('GET', KEYS[1])
if ARGV[1] == 'SUBMITTED' then
    if decision == 'CANCELLED' then return 'SKIP' end
    if decision then return decision end

    -- Check the entire basket before mutating any stock counter.
    for i = 2, #KEYS do
        local stock = tonumber(redis.call('GET', KEYS[i]) or '0')
        if stock < tonumber(ARGV[i]) then
            redis.call('SET', KEYS[1], 'SOLD_OUT')
            return 'SOLD_OUT'
        end
    end
    for i = 2, #KEYS do
        redis.call('DECRBY', KEYS[i], ARGV[i])
    end
    redis.call('SET', KEYS[1], 'RESERVED')
    return 'RESERVED'
end

if ARGV[1] == 'DECLINED' then
    if decision == 'CANCELLED' then return decision end
    if decision ~= 'RESERVED' then
        return redis.error_reply('Missing reservation for declined order')
    end
    for i = 2, #KEYS do
        redis.call('INCRBY', KEYS[i], ARGV[i])
    end
    redis.call('SET', KEYS[1], 'CANCELLED')
    return 'CANCELLED'
end
return 'SKIP'

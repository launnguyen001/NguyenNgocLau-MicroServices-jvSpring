-- Campaign close: reclaim unreserved allocated units back into the normal pool.
-- Idempotency is enforced by the caller's CLOSED status transition and movement idempotency key.
-- KEYS[1] = product:inventory:{inventoryId}:stock
-- KEYS[2] = product:flash-allocation:{inventoryId}:{lineId}:allocation
-- ARGV: expectedVersion, dbOnHand, dbAllocated, dbReserved, quantity, expectedLineVersion, dbLineAllocated
-- Return: 1 reclaimed, 0 inconsistent state, -1 invalid input.
local expectedVersion = tonumber(ARGV[1])
local dbOnHand = tonumber(ARGV[2])
local dbAllocated = tonumber(ARGV[3])
local dbReserved = tonumber(ARGV[4])
local quantity = tonumber(ARGV[5])
local expectedLineVersion = tonumber(ARGV[6])
local dbLineAllocated = tonumber(ARGV[7])

if not expectedVersion or not dbOnHand or not dbAllocated or not dbReserved or not quantity
   or not expectedLineVersion or not dbLineAllocated
   or expectedVersion < 0 or dbOnHand < 0 or dbAllocated < 0 or dbReserved < 0
   or quantity <= 0 or expectedLineVersion < 0 or dbLineAllocated < 0
   or dbLineAllocated > dbAllocated then
    return -1
end

local redisVersion = tonumber(redis.call('HGET', KEYS[1], 'version'))
if redisVersion ~= expectedVersion then
    redis.call('HSET', KEYS[1],
        'on_hand', dbOnHand,
        'allocated', dbAllocated,
        'reserved', dbReserved,
        'version', expectedVersion)
end

local lineVersion = tonumber(redis.call('HGET', KEYS[2], 'version'))
if lineVersion ~= expectedLineVersion then
    redis.call('HSET', KEYS[2],
        'allocated', dbLineAllocated,
        'version', expectedLineVersion)
end

local onHand = tonumber(redis.call('HGET', KEYS[1], 'on_hand'))
local allocated = tonumber(redis.call('HGET', KEYS[1], 'allocated'))
local lineAllocated = tonumber(redis.call('HGET', KEYS[2], 'allocated'))
if not onHand or not allocated or not lineAllocated
   or onHand < 0 or allocated < quantity or lineAllocated < quantity then
    return 0
end

redis.call('HSET', KEYS[1],
    'on_hand', onHand + quantity,
    'allocated', allocated - quantity,
    'version', expectedVersion + 1)
redis.call('HSET', KEYS[2],
    'allocated', lineAllocated - quantity,
    'version', expectedLineVersion + 1)
return 1

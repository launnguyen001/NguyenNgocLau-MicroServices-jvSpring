-- KEYS[1] = product:inventory:{inventoryId}:stock
-- ARGV: expectedVersion, onHandFromPostgres, reservedFromPostgres, requestedQuantity
-- Return: 1 reserved, 0 insufficient stock, -1 invalid/inconsistent input.
local expectedVersion = tonumber(ARGV[1])
local dbOnHand = tonumber(ARGV[2])
local dbReserved = tonumber(ARGV[3])
local quantity = tonumber(ARGV[4])

if not expectedVersion or not dbOnHand or not dbReserved or not quantity
   or expectedVersion < 0 or dbOnHand < 0 or dbReserved < 0 or quantity <= 0
   or dbReserved > dbOnHand then
    return -1
end

local redisVersion = tonumber(redis.call('HGET', KEYS[1], 'version'))
if redisVersion ~= expectedVersion then
    -- PostgreSQL is authoritative. Rebuild stale/missing Redis state from the locked DB row.
    redis.call('HSET', KEYS[1],
        'on_hand', dbOnHand,
        'reserved', dbReserved,
        'version', expectedVersion)
end

local onHand = tonumber(redis.call('HGET', KEYS[1], 'on_hand'))
local reserved = tonumber(redis.call('HGET', KEYS[1], 'reserved'))
if not onHand or not reserved or reserved > onHand then
    return -1
end

if (onHand - reserved) < quantity then
    return 0
end

redis.call('HSET', KEYS[1],
    'reserved', reserved + quantity,
    'version', expectedVersion + 1)
return 1

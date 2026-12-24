-- Meaning B: commit only decreases reserved; on_hand and allocated are untouched
-- because the units already left their source pool at allocation/reserve time.
-- KEYS[1] = product:inventory:{inventoryId}:stock
-- ARGV: expectedVersion, dbOnHand, dbAllocated, dbReserved, quantity
-- Return: 1 committed, 0 inconsistent state, -1 invalid input.
local expectedVersion = tonumber(ARGV[1])
local dbOnHand = tonumber(ARGV[2])
local dbAllocated = tonumber(ARGV[3])
local dbReserved = tonumber(ARGV[4])
local quantity = tonumber(ARGV[5])

if not expectedVersion or not dbOnHand or not dbAllocated or not dbReserved or not quantity
   or expectedVersion < 0 or dbOnHand < 0 or dbAllocated < 0 or dbReserved < 0 or quantity <= 0 then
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

local reserved = tonumber(redis.call('HGET', KEYS[1], 'reserved'))
if not reserved or reserved < quantity then
    return 0
end

redis.call('HSET', KEYS[1],
    'reserved', reserved - quantity,
    'version', expectedVersion + 1)
return 1

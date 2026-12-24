-- Meaning B: physical stock = on_hand + allocated + reserved.
-- KEYS[1] = product:inventory:{inventoryId}:stock
-- KEYS[2] = product:flash-allocation:{inventoryId}:{lineId}:allocation (FLASH_SALE only)
-- ARGV: expectedVersion, dbOnHand, dbAllocated, dbReserved, quantity,
--       sourceOrder, campaignActive ('1'/'0'), expectedLineVersion, dbLineAllocated
-- Return: 1 reserved, 0 insufficient pool, -1 invalid/inconsistent input.
local expectedVersion = tonumber(ARGV[1])
local dbOnHand = tonumber(ARGV[2])
local dbAllocated = tonumber(ARGV[3])
local dbReserved = tonumber(ARGV[4])
local quantity = tonumber(ARGV[5])
local sourceOrder = ARGV[6]
local campaignActive = ARGV[7]
local expectedLineVersion = tonumber(ARGV[8])
local dbLineAllocated = tonumber(ARGV[9])

if not expectedVersion or not dbOnHand or not dbAllocated or not dbReserved or not quantity
   or expectedVersion < 0 or dbOnHand < 0 or dbAllocated < 0 or dbReserved < 0 or quantity <= 0
   or (sourceOrder ~= 'NORMAL' and sourceOrder ~= 'FLASH_SALE') then
    return -1
end

local flash = (sourceOrder == 'FLASH_SALE')
if flash then
    if campaignActive ~= '1' or KEYS[2] == '' or not expectedLineVersion or not dbLineAllocated
       or expectedLineVersion < 0 or dbLineAllocated < 0 or dbLineAllocated > dbAllocated then
        return -1
    end
end

-- PostgreSQL is authoritative. Rebuild stale/missing hashes from the locked DB rows.
local redisVersion = tonumber(redis.call('HGET', KEYS[1], 'version'))
if redisVersion ~= expectedVersion then
    redis.call('HSET', KEYS[1],
        'on_hand', dbOnHand,
        'allocated', dbAllocated,
        'reserved', dbReserved,
        'version', expectedVersion)
end

if flash then
    local lineVersion = tonumber(redis.call('HGET', KEYS[2], 'version'))
    if lineVersion ~= expectedLineVersion then
        redis.call('HSET', KEYS[2],
            'allocated', dbLineAllocated,
            'version', expectedLineVersion)
    end
end

local onHand = tonumber(redis.call('HGET', KEYS[1], 'on_hand'))
local allocated = tonumber(redis.call('HGET', KEYS[1], 'allocated'))
local reserved = tonumber(redis.call('HGET', KEYS[1], 'reserved'))
if not onHand or not allocated or not reserved
   or onHand < 0 or allocated < 0 or reserved < 0 then
    return -1
end

if flash then
    local lineAllocated = tonumber(redis.call('HGET', KEYS[2], 'allocated'))
    if not lineAllocated or lineAllocated < 0 then
        return -1
    end
    if lineAllocated < quantity or allocated < quantity then
        return 0
    end
    redis.call('HSET', KEYS[1],
        'allocated', allocated - quantity,
        'reserved', reserved + quantity,
        'version', expectedVersion + 1)
    redis.call('HSET', KEYS[2],
        'allocated', lineAllocated - quantity,
        'version', expectedLineVersion + 1)
    return 1
end

-- NORMAL: consume from the normal sellable pool only.
if onHand < quantity then
    return 0
end
redis.call('HSET', KEYS[1],
    'on_hand', onHand - quantity,
    'reserved', reserved + quantity,
    'version', expectedVersion + 1)
return 1

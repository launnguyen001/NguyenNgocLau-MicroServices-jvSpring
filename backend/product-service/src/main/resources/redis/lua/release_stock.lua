-- Meaning B: release returns reserved units to their destination pool.
-- NORMAL / FLASH after CLOSED -> on_hand; FLASH while ACTIVE -> allocated + line allocation.
-- KEYS[1] = product:inventory:{inventoryId}:stock
-- KEYS[2] = product:flash-allocation:{inventoryId}:{lineId}:allocation (FLASH ACTIVE only)
-- ARGV: expectedVersion, dbOnHand, dbAllocated, dbReserved, quantity,
--       sourceOrder, campaignClosed ('1'/'0'), expectedLineVersion, dbLineAllocated
-- Return: 1 released, 0 inconsistent state, -1 invalid input.
local expectedVersion = tonumber(ARGV[1])
local dbOnHand = tonumber(ARGV[2])
local dbAllocated = tonumber(ARGV[3])
local dbReserved = tonumber(ARGV[4])
local quantity = tonumber(ARGV[5])
local sourceOrder = ARGV[6]
local campaignClosed = ARGV[7]
local expectedLineVersion = tonumber(ARGV[8])
local dbLineAllocated = tonumber(ARGV[9])

if not expectedVersion or not dbOnHand or not dbAllocated or not dbReserved or not quantity
   or expectedVersion < 0 or dbOnHand < 0 or dbAllocated < 0 or dbReserved < 0 or quantity <= 0
   or (sourceOrder ~= 'NORMAL' and sourceOrder ~= 'FLASH_SALE') then
    return -1
end

local flash = (sourceOrder == 'FLASH_SALE')
local toAllocation = flash and campaignClosed ~= '1'
if toAllocation and (KEYS[2] == '' or not expectedLineVersion or not dbLineAllocated
   or expectedLineVersion < 0 or dbLineAllocated < 0) then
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

if toAllocation then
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
   or onHand < 0 or allocated < 0 or reserved < quantity then
    return 0
end

if toAllocation then
    local lineAllocated = tonumber(redis.call('HGET', KEYS[2], 'allocated'))
    if not lineAllocated or lineAllocated < 0 then
        return 0
    end
    redis.call('HSET', KEYS[1],
        'allocated', allocated + quantity,
        'reserved', reserved - quantity,
        'version', expectedVersion + 1)
    redis.call('HSET', KEYS[2],
        'allocated', lineAllocated + quantity,
        'version', expectedLineVersion + 1)
    return 1
end

redis.call('HSET', KEYS[1],
    'on_hand', onHand + quantity,
    'reserved', reserved - quantity,
    'version', expectedVersion + 1)
return 1

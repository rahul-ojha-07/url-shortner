-- Atomic claim or read. All instances share a consumer name and recover
-- abandoned deliveries by idle time, including after a process restart.
local key, size = KEYS[1], ARGV[1]
local claimed = redis.pcall('XAUTOCLAIM', key, 'recorders', 'worker', 3000, '0-0', 'COUNT', size)
if claimed.err then
    if not string.find(claimed.err, 'NOGROUP') then return claimed end
    redis.call('XGROUP', 'CREATE', key, 'recorders', '0', 'MKSTREAM')
end
local entries = claimed[2]
if not entries or #entries == 0 then
    local result = redis.call('XREADGROUP', 'GROUP', 'recorders', 'worker',
        'COUNT', size, 'STREAMS', key, '>')
    if not result then return {} end
    entries = result[1][2]
end
local flat = {}
for _, entry in ipairs(entries) do
    table.insert(flat, entry[1])
    table.insert(flat, entry[2][2])
end
return flat

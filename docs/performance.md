# Warm guest redirects

On [b4596b3](https://github.com/rahul-ojha-07/url-shortner/commit/b4596b3), four concurrent clients received 2,000 correct redirects in **1.461 seconds**. The click workers fell behind during this burst.

| Requests/s | p50 | p95 | p99 | Redis hits / lookups | HTTP or transport errors |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1,369 | 2.63 ms | 5.07 ms | 6.57 ms | 2,000 / 2,000 (100%) | 0 |

## What the client measured

The [Node script](redirect-benchmark.mjs) creates one guest mapping on a fresh stack, warms it with 100 sequential GETs and times 2,000 more. Each client starts the next request after consuming the previous response. Timings include the local network round trip. The client checks HTTP 302 and the exact Location without following it. Percentiles use nearest ranks. The script subtracts Redis keyspace counters before and after the timed requests, so other traffic invalidates the ratio.

The host ran Windows with an Intel Core 7 240H and Node 26.15.1. Docker Desktop exposed 16 CPUs and 11.5 GiB to Linux containers. The stock Compose settings included MySQL 8, Redis 7, two click workers and a queue of 1,000. This short, single-key run excludes cold misses, owner revision checks, TLS and traffic over the internet. Use it as a local comparison only.

## Check click delivery separately

After the queue drained, MySQL held **1,368 events** and the mapping counter also read 1,368. The backend logged 732 dropped clicks out of 2,100 visits including warm-up. This benchmark predates Redis Streams. On current builds, check the stream backlog with `docker compose -f docker-compose.deploy.yml exec redis redis-cli XLEN linksnap:clicks:v1` in place of the dropped-click log check below.

## Reproduce

Save the script outside the repository if checking out the measured revision. Follow the [quick start](../README.md#quick-start) with a fresh Compose project and free ports. Wait for Spring Boot to finish starting. Keep the stack idle and run from the project root with Node 20 or newer.

```sh
node docs/redirect-benchmark.mjs
docker compose -f docker-compose.deploy.yml logs backend | grep -c 'Dropped click'
docker compose -f docker-compose.deploy.yml exec mysql sh -c 'mysql -u"$MYSQL_USER" -p "$MYSQL_DATABASE" -e "SELECT SUM(click_count) FROM url_mapping; SELECT COUNT(*) FROM click_event;"'
```

Supply the local database password when prompted. Recheck the totals until stable. Each run adds another link and more events, so compare deltas on a reused database. Use the same Compose project name for the script and the stack. Stop the stack with the [shutdown command](../README.md#stop-the-stack).

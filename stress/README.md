# LinkSnap load testing

Run from the repository root using Docker Compose. The dashboard uses the locally built `url-shortner-backend:latest` image. If it is missing or needs updating, build it first with `docker compose -f docker-compose.deploy.yml build backend`. Recreate the test stack after rebuilding.

```sh
docker compose -f stress/compose.yaml up -d
```

Open [127.0.0.1:9091](http://127.0.0.1:9091) and wait for **Test stack online**. Start with Smoke. Change one input at a time and repeat runs so you can compare them. Standard sends 2,000 visits. Heavy sends 50,000 and may saturate your machine. Stop cancels outstanding requests, though the backend can still finish work it accepted.

## What runs

- The dashboard runs one job at a time, even if you close the tab. Choose 1–500 accounts, 1–100 links per account, 1–1,000 visits per link and 1–100 concurrent requests. Runs are capped at 5,000 links and 100,000 visits.
- The runner registers unique accounts and uses their returned tokens to create links. It visits each generated key in rounds, checks HTTP 302 and the exact destination, and never follows a redirect. Each request times out after 10 seconds.
- Owner analytics checks begin after the redirect stage. They verify the key, destination and click count. A low count triggers up to three retries with waits of 0.5, 1.5 and 3 seconds between rounds. Unconfirmed clicks can reflect processing lag. Check `docker compose -f stress/compose.yaml exec redis redis-cli XLEN linksnap:clicks:v1` and inspect the backend logs for retries before diagnosing missing events.
- This measures HTTP API behavior. Angular rendering, external destinations, TLS and production network delays are outside the test. The runner shares the Docker host with the app. The test backend raises only the registration quota to 10,000 per window and disables SQL logging.

## Reading reports

A passed run requires valid responses and matching counts for every created link. Failed requests include incorrect redirects or response formats. Click mismatches are reported separately because the analytics request itself can succeed. Failed signups and creations skip dependent work. Progress counts planned operations, excluding retries.

Throughput counts completed requests in one-second buckets including partial seconds. The latency chart shows the 95th percentile across all stages per second. For runs longer than 50 seconds, the charts group seconds and show average throughput and peak one-second p95 per group. Hover over a bar or point for its interval. Overall averages include analytics waits. Use the redirect row for redirect-only throughput and latency. Stage rates include any waits between retries.

Use the run selector to review the last 20 reports. Export JSON includes settings, status counts, timing and chart data. Credentials and JWTs stay out of the reports.

## Isolation and cleanup

Only the dashboard publishes a port, bound to localhost. The test backend, MySQL and Redis use a private Compose network. Test data accumulates across runs. Stop the stack and discard test containers with the following command. Reports survive in the named volume.

```sh
docker compose -f stress/compose.yaml down
```

To remove the test database volumes and report history too, use `docker compose -f stress/compose.yaml down -v` while the stack exists. Export reports you need first. The regular app has separate storage.

Run the runner tests with `docker compose -f stress/compose.yaml exec -T dashboard node --test run.test.mjs` or `node --test stress/run.test.mjs` with Node 22+.

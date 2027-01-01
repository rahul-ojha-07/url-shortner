# HTTP, HTTPS and browser origins

[Project home](../README.md) · [Backend configuration](../url-shortner-backend/README.md#configuration) · [Frontend API address](../url-shortner-frontend/README.md#change-the-api-address)

Local development accepts HTTP and allows the Angular origin `http://localhost:4200` by default. Set `CORS_ALLOWED_ORIGINS` to a comma-separated list to use other frontend origins. Include the scheme and any non-default port. Omit paths, trailing slashes and wildcards.

## Production

Activate the `prod` or `production` Spring profile. The following example uses a TLS-terminating proxy. Pass these values to the Spring process. For the root Compose stack, add the variables to the backend service's `environment` block and replace its localhost CORS list. Adding them to `.env` alone will not override the service definition.

```dotenv
SPRING_PROFILES_ACTIVE=prod
PUBLIC_HTTPS_ORIGIN=https://links.example.org
CORS_ALLOWED_ORIGINS=https://app.example.org,https://admin.example.org
TRUSTED_PROXY_IPS=192.0.2.1
```

Use the public API origin for both `PUBLIC_HTTPS_ORIGIN` and the frontend's `apiUrl`. Route both `/api/*` and root-level short keys to Spring on this host. Serve the UI on the allowed app origin. The application returns HTTP 308 for insecure requests, preserving the path and query and using this fixed origin regardless of incoming host headers. Configure clients to use HTTPS from the first request to protect credentials and avoid redirects on preflight. Startup fails if the public origin is missing or any configured origin uses HTTP in production.

Leave `TRUSTED_PROXY_IPS` empty for direct TLS. For TLS termination, list only the exact IP addresses the backend sees as immediate proxy peers, separated by commas. Keep `server.forward-headers-strategy=none`. Each trusted proxy must strip client-supplied forwarding headers and set a single `X-Forwarded-Proto` based on the external connection. Only the value `https` from a trusted peer qualifies as secure on an HTTP connection. The application ignores forwarded host and client address headers for this decision. See [Spring's forwarding header guidance](https://docs.spring.io/spring-framework/reference/web/webmvc/filters.html).

The [Spring Security CORS filter](https://docs.spring.io/spring-security/reference/servlet/integrations/cors.html) handles preflight before JWT authentication. The allowed methods are GET, HEAD, POST, PATCH and OPTIONS. Browser clients can send Authorization and Content-Type headers. Cross-origin cookies are disabled.

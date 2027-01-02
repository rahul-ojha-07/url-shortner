# Angular web app

[Project home](../README.md) · [Backend setup](../url-shortner-backend/README.md) · [HTTP API](../docs/api.md) · [Request flow](../docs/architecture.md)

The client uses Angular 17.3 standalone components, RxJS, template-driven forms and Tailwind CSS. Nginx serves the built app in Docker.

## Run locally

Start the backend on port 8080. From `url-shortner-frontend/` use Node.js 20 (matching the Docker build) and npm. The project includes the Angular CLI.

```sh
npm ci
npm start
```

Open [localhost:4200](http://localhost:4200). The standalone backend allows this origin by default. When pairing the dev server with the root Docker stack, add `http://localhost:4200` to the backend service's CORS list and recreate that service.

## Change the API address

[app.config.ts](src/app/app.config.ts) waits for [AppConfigService](src/app/services/app-config.service.ts) to fetch `/assets/config.json` before startup. Both API calls and copied short links use this address. Use an origin reachable from the **browser**, without `/api` or a trailing slash.

```json
{
  "apiUrl": "http://localhost:8080"
}
```

- **Development** — edit [src/assets/config.json](src/assets/config.json) and reload.
- **Root Compose** defaults to `http://localhost:${BACKEND_PORT:-8080}`. Set `API_URL=https://links.example.org:8443` and `CORS_ALLOWED_ORIGINS=https://app.example.org` in the root `.env` for a separate public frontend. Include any non-default frontend port. Recreate both services with `docker compose -f docker-compose.deploy.yml up -d backend frontend` using the same images.
- **Static deployment** — replace the served `assets/config.json` and reload. No TypeScript rebuild is needed. Check the served JSON in the browser's Network panel if bootstrap fails.

The [entrypoint](entrypoint.sh) writes the public origin to the served JSON at container startup. [Nginx](nginx.conf) falls back to `index.html` for Angular routes. Its API proxy example is commented out. Configure [allowed browser origins](../docs/transport.md) on the API and use HTTPS for both origins in production.

## Find a feature

[app.routes.ts](src/app/app.routes.ts) registers the following screens. Unknown routes return to home.

| Route | Component | Behavior |
| --- | --- | --- |
| `/` | [Home](src/app/components/home/home.component.ts) | Create a link, copy it or download its QR code as a PNG. The alias field appears when signed in. |
| `/register` | [Register](src/app/components/register/register.component.ts) | Submit display name, email and password, then return home. |
| `/login` | [Login](src/app/components/login/login.component.ts) | Sign in with email and password, then return home. |
| `/dashboard` | [Dashboard](src/app/components/dashboard/dashboard.component.ts) | Manage links, copy URLs and download QR codes. [authGuard](src/app/auth.guard.ts) sends guests to login. |
| `/analytics` | [Analytics](src/app/components/analytics/analytics.component.ts) | Load the selected key or enter one to see recent visits and device shares. Anyone can open the form. The API enforces ownership and the UI prompts guests to sign in. |

[AppComponent](src/app/app.component.ts) contains the live navigation, footer and theme toggle in its [template](src/app/app.component.html). It reads `theme` from local storage, falling back to the system preference. Each feature component has its own HTML and CSS alongside its TypeScript.

## State and HTTP requests

- [AuthService](src/app/services/auth.service.ts) stores `token` in local storage and publishes signed-in state through a `BehaviorSubject`. Logout clears it and navigates to login. The guard checks local presence only. If a token expires, log out and sign in again.
- [authInterceptor](src/app/auth.interceptor.ts) adds the bearer token to every Angular HttpClient request when present, including the config fetch. Review the interceptor before adding requests to other origins.
- [UrlShortenerService](src/app/services/url-shortener.service.ts) defines the payload types and returns observables for creation, dashboard and analytics calls. Keep these types aligned with the [API examples](../docs/api.md).
- [apiErrorMessage](src/app/services/api-error.ts) prefers field instructions for 4xx responses, then the server message, then a component fallback. Analytics handles 401 separately and shares a message for 403 and 404.

## Test and build

```sh
npm test -- --watch=false --browsers=ChromeHeadless
npm run build
docker build -t url-shortner-frontend .
```

Karma needs Chrome or Chromium. The Jasmine specs cover the app shell, home form, analytics and URL service. Use `npm test` for watch mode or `npm run watch` for continuous development builds.

The production build writes `dist/url-shortner-frontend/browser/`. The [Dockerfile](Dockerfile) copies this directory into Nginx. To run just that image locally use `docker run --rm -p 8081:80 url-shortner-frontend` and allow `http://localhost:8081` in the backend CORS configuration.

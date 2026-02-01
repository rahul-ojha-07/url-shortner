# URL Shortener - Frontend

Angular application for the URL Shortener service.

## 🛠 Tech Stack
- **Framework**: Angular 17+
- **Styling**: CSS (Flexbox/Grid), Responsive Design
- **Server**: Nginx (for Docker production build)

## 🚀 Running Locally

### Prerequisites
- Node.js 20+
- NPM
- Angular CLI (`npm install -g @angular/cli`)

### Steps
1.  **Navigate to frontend directory**:
    ```bash
    cd url-shortner-frontend
    ```

2.  **Install dependencies**:
    ```bash
    npm install
    ```

3.  **Start Development Server**:
    ```bash
    ng serve
    ```
    Access the app at `http://localhost:4200`.

    > **Note**: Ensure the backend is running and configured to allow CORS from `http://localhost:4200` (default in dev).

## ⚙️ Configuration (Runtime)
The application uses a **Runtime Configuration** approach. It loads `assets/config.json` at startup.

**`src/assets/config.json`**:
```json
{
  "apiUrl": "http://localhost:8080"
}
```
You can modify this file to point to a different backend URL without rebuilding the code.

## 🐳 Docker Build

In Docker, `envsubst` is used to replace values in `config.json` with environment variables.

1.  **Build the image**:
    ```bash
    docker build -t url-shortner-frontend .
    ```

2.  **Run with custom config**:
    ```bash
    docker run -p 80:80 -e API_URL="http://my-backend-api.com" url-shortner-frontend
    ```

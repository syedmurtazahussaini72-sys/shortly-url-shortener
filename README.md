# Shortly — URL shortener

A small URL-shortening app with a React/Vite frontend and a Java HTTP API. The backend stores links in `backend/data/urls.properties`, so links remain available after the server restarts.

## Requirements

- Java 17 or newer
- Node.js and npm

## Run locally

1. In the project root, start the backend with `backend\run.bat`. It compiles the Java source and starts the API on port `8080`.
2. In a second terminal, run:

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

3. Open the Vite URL shown in the terminal (normally `http://localhost:5173`).

The frontend proxies API calls to port `8080`. Short links use `http://localhost:8080/{code}` and redirect to the saved destination.

## Configuration

- `PORT`: API port (default `8080`)
- `PUBLIC_BASE_URL`: base URL included in newly created links (default `http://localhost:{PORT}`)
- `SHORTENER_DATA_FILE`: persistent properties-file location (default `backend/data/urls.properties`)

The backend exposes `POST /api/shorten` (plain-text URL body), `GET /api/links` (saved links as JSON), and `GET /{code}` (redirect).

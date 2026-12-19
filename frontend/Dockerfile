# ---------- Base ----------
FROM node:22-alpine AS base
WORKDIR /app
ENV CI=true

# ---------- Dependencies ----------
FROM base AS deps
COPY package*.json ./
RUN npm install

# ---------- Development server (default target, port 5173) ----------
FROM deps AS development
COPY . .
ARG VITE_API_BASE_URL=http://localhost:1437/api
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL
ARG VITE_GOOGLE_CLIENT_ID=
ENV VITE_GOOGLE_CLIENT_ID=$VITE_GOOGLE_CLIENT_ID
EXPOSE 5173
CMD ["npm", "run", "dev"]

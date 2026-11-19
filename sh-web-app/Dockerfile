FROM --platform=$BUILDPLATFORM node:24-alpine AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci
COPY index.html vite.config.js ./
COPY src ./src
# The app is served at https://samat-dev.space/smart-health/. API calls go to /smart-health/<service>/...
# on the same origin, and nginx forwards them to the gateway.
ARG BASE_PATH=/smart-health/
ARG VITE_API_URL=/smart-health
ENV BASE_PATH=${BASE_PATH} VITE_API_URL=${VITE_API_URL}
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.30-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist /usr/share/nginx/html/smart-health

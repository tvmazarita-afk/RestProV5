FROM node:20-bookworm-slim AS build
WORKDIR /app
COPY package*.json ./
RUN npm install
COPY tsconfig.json ./
COPY prisma ./prisma
COPY src ./src
RUN npx prisma generate && npm run build

FROM node:20-bookworm-slim AS runtime
ENV NODE_ENV=production
WORKDIR /app
COPY package*.json ./
COPY --from=build /app/node_modules ./node_modules
COPY --from=build /app/dist ./dist
COPY prisma ./prisma
RUN mkdir -p /tmp/restpro-uploads && chown -R node:node /app /tmp/restpro-uploads
USER node
EXPOSE 8080
CMD ["sh", "-c", "npx prisma migrate deploy && node dist/provision-tenant.js && node dist/server.js"]

FROM node:20-alpine

WORKDIR /app

# Install production dependencies first for better layer caching
COPY package*.json ./
RUN npm ci --omit=dev && npm cache clean --force

# Copy server source files
COPY server.js balances.js ponto.js ./
COPY scripts ./scripts
COPY public ./public

# Writable data directory for persisted state files
RUN mkdir -p /data && chown -R node:node /app /data

ENV NODE_ENV=production \
    PORT=8000 \
    INVOICE_STATE_FILE=/data/.invoices.json \
    PAYOUT_STATE_FILE=/data/.payout-account.json

EXPOSE 8000

USER node

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:${PORT}/api/health | grep -q '"ok":true' || exit 1

CMD ["node", "server.js"]

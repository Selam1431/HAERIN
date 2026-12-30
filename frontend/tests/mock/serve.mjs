// Runs the stand-in API on its own port, for browser tests and for looking at
// the shop without the backend:  npm run dev:mock
import { createServer } from 'node:http';
import { createApi } from './api.mjs';

const port = Number(process.env.MOCK_PORT ?? 8099);
let api = createApi();
createServer((request, response) => {
  let text = '';
  request.on('data', (part) => (text += part));
  request.on('end', () => {
    const send = (status, body, headers = {}) => {
      response.writeHead(status, { 'Content-Type': 'application/json', ...headers });
      response.end(typeof body === 'string' ? body : JSON.stringify(body));
    };
    let body;
    try {
      body = text ? JSON.parse(text) : undefined;
    } catch {
      return send(400, { message: 'The request body is not valid JSON for this operation' });
    }
    // Test controls. They exist only in this stand-in.
    if (request.url === '/__test/reset') {
      api = createApi();
      return send(200, {});
    }
    if (request.url === '/__test/state') {
      Object.assign(api.state, body);
      for (const [id, stock] of Object.entries(body?.stock ?? {})) {
        const product = api.products.find((p) => p.productId === Number(id));
        if (product) product.stock = stock;
      }
      return send(200, { log: api.state.log, orders: api.orders.length });
    }
    const answer = api.handle(request.method, request.url, request.headers.authorization, body);
    if (answer.drop) return request.socket.destroy();
    send(answer.status, answer.raw ?? answer.body, answer.headers);
  });
}).listen(port, '127.0.0.1', () => console.log(`Stand-in API on http://127.0.0.1:${port}`));

async function GET({ request }) {
  return new Response(
    JSON.stringify({
      error: "WebSocket endpoint not accessible via HTTP GET",
      message: "Use WebSocket protocol: ws://localhost:8096/ws",
      docs: "See src/hooks.server.js for WebSocket server initialization"
    }),
    {
      status: 400,
      headers: { "Content-Type": "application/json" }
    }
  );
}
async function POST({ request }) {
  return new Response(
    JSON.stringify({
      error: "WebSocket endpoint not accessible via HTTP POST",
      message: "Use WebSocket protocol: ws://localhost:8096/ws",
      docs: "See src/hooks.server.js for WebSocket server initialization"
    }),
    {
      status: 400,
      headers: { "Content-Type": "application/json" }
    }
  );
}

export { GET, POST };
//# sourceMappingURL=_server-Bmt--Tfo.js.map

const http = require('http');
const { WebSocketServer } = require('ws');

const PORT = process.env.PORT || 3000;

// HTTP endpoint for Render health checks & browser verification
const server = http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8' });
  res.end('Hojreh Turbo Matchmaking Server Online\n');
});

const wss = new WebSocketServer({ server });

let queue = [];

function startRoom(players) {
  const roomId = 'room_' + Date.now();
  console.log(`Starting ${roomId} with ${players.length} human(s)`);
  players.forEach((p, idx) => {
    p.roomPlayers = players;
    p.playerIdx = idx;
    if (p.readyState === 1) {
      p.send(JSON.stringify({
        type: 'MATCH_START',
        isBotMatch: players.length < 3,
        roomId
      }));
    }
  });
}

wss.on('connection', (ws, req) => {
  ws.isAlive = true;
  ws.on('pong', () => { ws.isAlive = true; });
  console.log('Phone connected from:', req.headers['x-forwarded-for'] || req.socket.remoteAddress);

  ws.on('message', (raw) => {
    let msg;
    try {
      msg = JSON.parse(raw.toString());
    } catch {
      return;
    }

    if (msg.type === 'JOIN_QUEUE') {
      ws.playerName = msg.name || 'Player';
      queue = queue.filter((p) => p !== ws && p.readyState === 1);
      queue.push(ws);
      console.log(`Queue size: ${queue.length} (${ws.playerName})`);

      // Starts match as soon as 2+ humans join (fills 3rd slot with bot if 2 humans)
      if (queue.length >= 2) {
        const players = queue.splice(0, 3);
        startRoom(players);
      }
    } else if (msg.type === 'THROW_ROTTEN' && ws.roomPlayers) {
      const others = ws.roomPlayers.filter((p) => p !== ws);
      const targetSocket = others[msg.target] || others[0];
      if (targetSocket && targetSocket.readyState === 1) {
        targetSocket.send(JSON.stringify({ type: 'ATTACK_ROTTEN' }));
      }
    } else if (msg.type === 'STATE_UPDATE' && ws.roomPlayers) {
      ws.roomPlayers.forEach((p) => {
        if (p !== ws && p.readyState === 1) {
          p.send(JSON.stringify({
            type: 'OPPONENT_UPDATE',
            enemyIndex: ws.playerIdx,
            score: msg.score || 0,
            rotten: msg.rotten || 0,
            booster: msg.booster || ''
          }));
        }
      });
    }
  });

  ws.on('close', () => {
    queue = queue.filter((p) => p !== ws);
    console.log('Phone disconnected. Queue size:', queue.length);
  });
});

// Keep WebSocket connections alive through Render's reverse proxy
const heartbeat = setInterval(() => {
  wss.clients.forEach((ws) => {
    if (ws.isAlive === false) return ws.terminate();
    ws.isAlive = false;
    ws.ping();
  });
}, 25000);

wss.on('close', () => clearInterval(heartbeat));

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Hojreh Turbo server listening on port ${PORT}`);
});

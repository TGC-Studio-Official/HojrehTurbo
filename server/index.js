const { WebSocketServer } = require('ws');
const PORT = process.env.PORT || 3000;
const wss = new WebSocketServer({ host: '0.0.0.0', port: PORT });

let queue = [];

function startRoom(players) {
  const roomId = 'room_' + Date.now();
  console.log(`Starting ${roomId} with ${players.length} human(s)`);
  players.forEach((p, idx) => {
    p.roomPlayers = players;
    p.playerIdx = idx;
    p.send(JSON.stringify({
      type: 'MATCH_START',
      isBotMatch: players.length < 3,
      roomId
    }));
  });
}

wss.on('connection', (ws, req) => {
  console.log('Phone connected from:', req.socket.remoteAddress);

  ws.on('message', (raw) => {
    const msg = JSON.parse(raw.toString());
    console.log('Received:', msg);

    if (msg.type === 'JOIN_QUEUE') {
      queue = queue.filter((p) => p !== ws && p.readyState === 1);
      queue.push(ws);
      console.log('Queue size:', queue.length);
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
            score: msg.score,
            rotten: msg.rotten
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

console.log(`Hojreh Turbo 2-phone test server running on ws://0.0.0.0:${PORT}`);

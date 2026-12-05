const { WebSocketServer } = require('ws');
const PORT = process.env.PORT || 3000;
const wss = new WebSocketServer({ port: PORT });

let queue = [];

wss.on('connection', (ws) => {
  ws.on('message', (raw) => {
    const msg = JSON.parse(raw.toString());
    if (msg.type === 'JOIN_QUEUE') {
      queue.push(ws);
      if (queue.length >= 3) {
        const players = queue.splice(0, 3);
        const roomId = 'room_' + Date.now();
        players.forEach((p, idx) => {
          p.roomPlayers = players;
          p.playerIdx = idx;
          p.send(JSON.stringify({ type: 'MATCH_START', isBotMatch: false, roomId }));
        });
      }
    } else if (msg.type === 'THROW_ROTTEN' && ws.roomPlayers) {
      const others = ws.roomPlayers.filter((p) => p !== ws);
      const targetSocket = others[msg.target] || others[0];
      if (targetSocket && targetSocket.readyState === 1) {
        targetSocket.send(JSON.stringify({ type: 'ATTACK_ROTTEN' }));
      }
    }
  });

  ws.on('close', () => {
    queue = queue.filter((p) => p !== ws);
  });
});

console.log(`Hojreh Turbo 1v1v1 server listening on port ${PORT}`);

const http = require('http');
const { WebSocketServer } = require('ws');

const PORT = process.env.PORT || 3000;

const server = http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8' });
  res.end('Hojreh Turbo Matchmaking Server Online\n');
});

const wss = new WebSocketServer({ server });

let queue1v1 = [];
let queue1v1v1 = [];
let backfillTimer = null;

function startRoom(players, fillWithBot = false) {
  const roomId = 'room_' + Date.now();
  console.log(`Starting ${roomId} with ${players.length} human(s), fillWithBot=${fillWithBot}`);
  players.forEach((p, idx) => {
    p.roomPlayers = players;
    p.playerIdx = idx;
    if (p.readyState === 1) {
      p.send(JSON.stringify({
        type: 'MATCH_START',
        isBotMatch: fillWithBot,
        roomId
      }));
    }
  });
}

function cleanQueues(ws) {
  queue1v1 = queue1v1.filter((p) => p !== ws && p.readyState === 1);
  queue1v1v1 = queue1v1v1.filter((p) => p !== ws && p.readyState === 1);
  if (queue1v1v1.length < 2 && backfillTimer) {
    clearTimeout(backfillTimer);
    backfillTimer = null;
  }
}

wss.on('connection', (ws, req) => {
  ws.isAlive = true;
  ws.on('pong', () => { ws.isAlive = true; });
  console.log('Phone connected from:', req.headers['x-forwarded-for'] || req.socket.remoteAddress);

  ws.on('message', (raw) => {
    let msg;
    try { msg = JSON.parse(raw.toString()); } catch { return; }

    if (msg.type === 'JOIN_QUEUE') {
      ws.playerName = msg.name || 'Player';
      const mode = msg.mode === '1v1' ? '1v1' : '1v1v1';
      cleanQueues(ws);

      if (mode === '1v1') {
        queue1v1.push(ws);
        console.log(`1v1 queue size: ${queue1v1.length} (${ws.playerName})`);
        if (queue1v1.length >= 2) {
          startRoom(queue1v1.splice(0, 2), false);
        }
      } else {
        queue1v1v1.push(ws);
        console.log(`1v1v1 queue size: ${queue1v1v1.length} (${ws.playerName})`);
        if (queue1v1v1.length >= 3) {
          if (backfillTimer) { clearTimeout(backfillTimer); backfillTimer = null; }
          startRoom(queue1v1v1.splice(0, 3), false);
        } else if (queue1v1v1.length === 2 && !backfillTimer) {
          // Wait 8 seconds for a 3rd human; otherwise start with a bot in slot 3
          backfillTimer = setTimeout(() => {
            backfillTimer = null;
            queue1v1v1 = queue1v1v1.filter((p) => p.readyState === 1);
            if (queue1v1v1.length >= 2) {
              const count = Math.min(3, queue1v1v1.length);
              startRoom(queue1v1v1.splice(0, count), count < 3);
            }
          }, 8000);
        }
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
    cleanQueues(ws);
    console.log(`Phone disconnected. 1v1=${queue1v1.length}, 1v1v1=${queue1v1v1.length}`);
  });
});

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

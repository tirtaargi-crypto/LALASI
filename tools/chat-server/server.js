// LALASI chat server: one WebSocket endpoint. Keeps users, rooms and the last messages in memory and in data.json.
// Run:  npm install && node server.js        (PORT env var, default 8080)
// In the app: Obrolan > roda gigi > Alamat server  ->  wss://your-host   (or ws://IP:8080 on the same Wi-Fi)

const fs = require('fs');
const http = require('http');
const { WebSocketServer } = require('ws');

const PORT = process.env.PORT || 8080;
const DATA = process.env.DATA_FILE || './data.json';
const MAX_MESSAGES = 400;

let db = { users: {}, rooms: {} };           // users: id -> {id,name,code}; rooms: id -> room (same shape as the app's ChatRoom JSON)
try { db = JSON.parse(fs.readFileSync(DATA, 'utf8')); } catch (_) {}
let dirty = false;
setInterval(() => { if (dirty) { dirty = false; fs.writeFile(DATA, JSON.stringify(db), () => {}); } }, 3000);

const sockets = new Map();                    // uid -> Set<ws>
const now = () => Date.now();
const system = (text, t) => ({ id: `sys_${t}_${Math.random().toString(36).slice(2, 8)}`, s: '', sn: '', x: text, ts: t, re: '', rx: {}, del: false, tr: null, k: 'system' });
const member = (room, id) => room.m.find(m => m.id === id);
const push = (room, msg) => { room.msgs.push(msg); if (room.msgs.length > MAX_MESSAGES) room.msgs.splice(0, room.msgs.length - MAX_MESSAGES); };

// ---- the same rules as RoomOps in the app ----
function applyOp(room, op, by, t) {
  const actor = member(room, by);
  if (op.o === 'join') {
    if (actor) return false;
    const m = { id: by, name: (op.n || 'Pengguna').slice(0, 30), admin: room.m.length === 0, at: t };
    room.m.push(m); push(room, system(`${m.name} bergabung`, t)); return true;
  }
  if (!actor) return false;
  const admin = actor.admin;
  switch (op.o) {
    case 'send': {
      if (room.g && room.oas && !admin) return false;
      if (room.msgs.some(x => x.id === op.msg.id)) return false;
      const msg = { ...op.msg, s: by, sn: actor.name, ts: t, x: String(op.msg.x || '').slice(0, 4000) };
      push(room, msg); return true;
    }
    case 'react': {
      const m = room.msgs.find(x => x.id === op.mid); if (!m || m.del) return false;
      m.rx = m.rx || {};
      if (m.rx[by] === op.e || !op.e) delete m.rx[by]; else m.rx[by] = op.e;
      return true;
    }
    case 'del': {
      const m = room.msgs.find(x => x.id === op.mid); if (!m) return false;
      if (m.s !== by && !(room.g && admin)) return false;
      m.del = true; m.x = ''; m.tr = null; m.rx = {}; return true;
    }
    case 'rename': {
      if (!room.g || (room.oae && !admin) || !String(op.n || '').trim()) return false;
      room.n = String(op.n).trim().slice(0, 40); push(room, system(`${actor.name} mengganti nama grup menjadi ${room.n}`, t)); return true;
    }
    case 'theme': room.th = String(op.th).slice(0, 20); push(room, system(`${actor.name} mengganti tema obrolan`, t)); return true;
    case 'flags': if (!room.g || !admin) return false; room.oas = !!op.oas; room.oae = !!op.oae; return true;
    case 'admin': {
      const tg = member(room, op.t); if (!tg || !room.g || !admin || tg.admin === !!op.a) return false;
      tg.admin = !!op.a; push(room, system(op.a ? `${tg.name} sekarang admin` : `${tg.name} bukan admin lagi`, t)); return true;
    }
    case 'kick': {
      const tg = member(room, op.t); if (!tg || !room.g || !admin || op.t === by) return false;
      room.m = room.m.filter(x => x.id !== op.t); push(room, system(`${actor.name} mengeluarkan ${tg.name}`, t));
      room._removed = [op.t]; return true;
    }
    case 'leave': {
      if (!room.g) return false;
      room.m = room.m.filter(x => x.id !== by);
      if (room.m.length && !room.m.some(x => x.admin)) room.m.reduce((a, b) => (a.at <= b.at ? a : b)).admin = true;
      push(room, system(`${actor.name} keluar`, t)); room._removed = [by]; return true;
    }
    case 'listen': {
      if (op.ls) { op.ls.at = t; }   // the server's clock is the one everybody follows
      room.ls = op.ls || null; return true;
    }
  }
  return false;
}

function send(ws, o) { if (ws.readyState === 1) ws.send(JSON.stringify(o)); }
function toUser(uid, o) { (sockets.get(uid) || []).forEach(ws => send(ws, o)); }
function publicRoom(r) { const { _removed, ...rest } = r; return rest; }
function broadcast(room) {
  const removed = room._removed || []; delete room._removed;
  room.m.forEach(m => toUser(m.id, { t: 'room', room: publicRoom(room) }));
  removed.forEach(uid => toUser(uid, { t: 'removed', room: room.id }));
  if (!room.m.length) delete db.rooms[room.id];
  dirty = true;
}

const server = http.createServer((req, res) => { res.writeHead(200); res.end('LALASI chat server'); });
const wss = new WebSocketServer({ server });

wss.on('connection', (ws) => {
  let uid = null;
  ws.on('message', (raw) => {
    let m; try { m = JSON.parse(raw); } catch (_) { return; }
    const t = now();
    if (m.t === 'hello') {
      uid = String(m.uid || '').slice(0, 32); if (!uid) return;
      const u = db.users[uid] || (db.users[uid] = { id: uid, name: 'Pengguna', code: String(m.code || uid.slice(0, 8)).toUpperCase() });
      u.name = String(m.name || u.name).slice(0, 30); u.code = String(m.code || u.code).toUpperCase();
      // keep the names inside rooms current
      Object.values(db.rooms).forEach(r => { const mm = member(r, uid); if (mm) mm.name = u.name; });
      if (!sockets.has(uid)) sockets.set(uid, new Set()); sockets.get(uid).add(ws);
      send(ws, { t: 'hello_ok', now: t });
      send(ws, { t: 'sync', rooms: Object.values(db.rooms).filter(r => member(r, uid)).map(publicRoom) });
      dirty = true; return;
    }
    if (!uid) return;
    const me = db.users[uid];
    if (m.t === 'put') {                         // a group made on the phone (maybe offline): the server adopts it if the id and code are free
      const r = m.room; if (!r || !r.id || !r.g) return;
      if (db.rooms[r.id]) { const ex = db.rooms[r.id]; if (member(ex, uid)) broadcast(ex); return; }
      if (Object.values(db.rooms).some(x => x.c === r.c)) { send(ws, { t: 'error', m: 'Kode grup sudah dipakai.' }); return; }
      if (!r.m || !r.m.length || !r.m.some(x => x.id === uid && x.admin)) return;
      r.m = r.m.filter(x => x.id === uid || db.users[x.id]);   // only people the server knows
      db.rooms[r.id] = { ...r, msgs: (r.msgs || []).slice(-MAX_MESSAGES) }; broadcast(db.rooms[r.id]); return;
    }
    if (m.t === 'join') {
      const room = Object.values(db.rooms).find(r => r.g && r.c === String(m.code || '').toUpperCase());
      if (!room) { send(ws, { t: 'error', m: 'Kode grup tidak ditemukan.' }); return; }
      if (!member(room, uid)) applyOp(room, { o: 'join', n: me.name }, uid, t);
      send(ws, { t: 'joined', room: publicRoom(room) }); broadcast(room); return;
    }
    if (m.t === 'dm') {
      const other = Object.values(db.users).find(u => u.code === String(m.code || '').toUpperCase());
      if (!other) { send(ws, { t: 'error', m: 'Kode pengguna tidak ditemukan.' }); return; }
      const id = 'dm_' + [uid, other.id].sort().join('_');
      let room = db.rooms[id];
      if (!room) {
        room = db.rooms[id] = { id, n: '', g: false, c: '', m: [{ id: uid, name: me.name, admin: false, at: t }, { id: other.id, name: other.name, admin: false, at: t }], th: 'lalasi', oas: false, oae: false, ls: null, ca: t, lr: 0, msgs: [] };
      }
      send(ws, { t: 'joined', room: publicRoom(room) }); broadcast(room); return;
    }
    if (m.t === 'op') {
      const room = db.rooms[m.room]; if (!room || !m.op) return;
      if (applyOp(room, m.op, uid, t)) broadcast(room);
      else send(ws, { t: 'room', room: publicRoom(room) });   // refused: put the sender back in line with the real room
    }
  });
  ws.on('close', () => { if (uid && sockets.has(uid)) { sockets.get(uid).delete(ws); } });
});

server.listen(PORT, () => console.log('LALASI chat server on :' + PORT));

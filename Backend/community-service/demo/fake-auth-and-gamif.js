// Serveur de simulation Node.js pour tester en standalone quand auth-service (8081)
// et gamification-service (8084) ne sont pas démarrés.
// Génère aussi un VRAI jeton JWT HS512 (ROLE_ADMIN / ROLE_STUDENT) sur POST /api/auth/login !
//   node demo/fake-auth-and-gamif.js
const http = require("http");
const crypto = require("crypto");

const JWT_SECRET = process.env.JWT_SECRET || "skillquest_super_secret_jwt_key_2026_at_least_256_bits_long_and_robust_security";

function signHs512Jwt(payload) {
  const b64url = (obj) => Buffer.from(JSON.stringify(obj)).toString("base64url");
  const header = b64url({ alg: "HS512", typ: "JWT" });
  const body = b64url(payload);
  const sig = crypto.createHmac("sha512", JWT_SECRET).update(`${header}.${body}`).digest("base64url");
  return `${header}.${body}.${sig}`;
}

const users = {
  "9823f4a1-7c2a-4a61-b952-000000000001": {
    id: "9823f4a1-7c2a-4a61-b952-000000000001",
    fullName: "Sarah Benali",
    email: "sarah.dev@example.com",
    roles: ["ROLE_STUDENT"],
    isActive: true,
    avatarUrl: "https://api.dicebear.com/9.x/initials/svg?seed=Sarah"
  },
  "1029ab42-1111-2222-3333-000000000002": {
    id: "1029ab42-1111-2222-3333-000000000002",
    fullName: "Anas Etudiant",
    email: "anas@skillquest.dev",
    roles: ["ROLE_STUDENT"],
    isActive: true,
    avatarUrl: "https://api.dicebear.com/9.x/initials/svg?seed=Anas"
  },
  "00000000-0000-0000-0000-000000000099": {
    id: "00000000-0000-0000-0000-000000000099",
    fullName: "Admin SkillQuest",
    email: "admin.demo@esprit.tn",
    roles: ["ROLE_ADMIN"],
    isActive: true,
    avatarUrl: "https://api.dicebear.com/9.x/initials/svg?seed=Admin"
  }
};

const authServer = http.createServer((req, res) => {
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");
  res.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  if (req.method === "OPTIONS") { res.writeHead(204); res.end(); return; }

  if (req.method === "POST" && req.url === "/api/auth/login") {
    let raw = "";
    req.on("data", (chunk) => (raw += chunk));
    req.on("end", () => {
      const body = JSON.parse(raw || "{}");
      const isAdmin = (body.email || "").toLowerCase().includes("admin");
      const user = isAdmin ? users["00000000-0000-0000-0000-000000000099"] : users["9823f4a1-7c2a-4a61-b952-000000000001"];
      const now = Math.floor(Date.now() / 1000);
      const accessToken = signHs512Jwt({
        sub: user.id,
        email: user.email,
        roles: user.roles,
        iat: now,
        exp: now + 3600
      });
      console.log(`[Fake auth-service:8081] POST /api/auth/login -> ${user.email} (${user.roles.join(",")})`);
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ accessToken, tokenType: "Bearer", expiresIn: 3600, user }));
    });
    return;
  }

  const match = req.url.match(/^\/api\/auth\/users\/([^/]+)\/summary$/);
  if (req.method === "GET" && match) {
    const id = decodeURIComponent(match[1]);
    const user = users[id] || {
      id,
      fullName: `Etudiant Demo (${id.slice(0, 6)})`,
      email: "demo@skillquest.dev",
      roles: ["ROLE_STUDENT"],
      isActive: true,
      avatarUrl: `https://api.dicebear.com/9.x/initials/svg?seed=${encodeURIComponent(id)}`
    };
    console.log(`[Fake auth-service:8081] GET ${req.url} -> ${user.fullName}`);
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify(user));
    return;
  }
  res.writeHead(404);
  res.end();
});

const gamifServer = http.createServer((req, res) => {
  const match = req.url.match(/^\/api\/certifications\/([^/]+)$/);
  if (req.method === "GET" && match) {
    const userId = decodeURIComponent(match[1]);
    const payload = {
      userId,
      totalXP: 450,
      verifiedBadges: [{ id: 1, badgeCode: "FIRST_STEPS", title: "Premiers pas" }]
    };
    console.log(`[Fake gamification-service:8084] GET ${req.url} -> 1 badge`);
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify(payload));
    return;
  }
  res.writeHead(404);
  res.end();
});

authServer.listen(8081, () => console.log("Fake auth-service pret sur http://localhost:8081 (inclut POST /api/auth/login HS512)"));
gamifServer.listen(8084, () => console.log("Fake gamification-service pret sur http://localhost:8084"));

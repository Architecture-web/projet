import assert from 'node:assert/strict';
import { test } from 'node:test';

import { buildInstance, localIpAddress, startEurekaRegistration } from '../src/eureka.js';
import { silentLogger } from '../testing/helpers.js';

const logger = { ...silentLogger, warn() {} };

function fakeEureka() {
  const calls = [];
  const server = { calls, up: true, knows: false };
  server.fetch = async (url, options) => {
    if (!server.up) {
      throw new Error('ECONNREFUSED');
    }
    calls.push({ method: options.method, url, body: options.body });
    if (options.method === 'POST') {
      server.knows = true;
      return { ok: true, status: 204 };
    }
    return server.knows ? { ok: true, status: 200 } : { ok: false, status: 404 };
  };
  return server;
}

function register(server) {
  return startEurekaRegistration({
    url: 'http://localhost:8761/eureka/', port: 8088, ipAddress: '10.0.0.5',
    intervalMs: 60_000, fetchFn: server.fetch, logger
  });
}

test('la fiche d\'instance porte le nom, le port et la page de santé', () => {
  const instance = buildInstance({ port: 8088, ipAddress: '10.0.0.5' });

  assert.equal(instance.app, 'JOB-NOTIFICATION-SERVICE');
  assert.equal(instance.instanceId, 'job-notification-service:8088');
  assert.equal(instance.port.$, 8088);
  assert.equal(instance.healthCheckUrl, 'http://10.0.0.5:8088/health');
});

test('l\'adresse locale ignore l\'interface de bouclage', () => {
  const interfaces = {
    lo: [{ family: 'IPv4', internal: true, address: '127.0.0.1' }],
    wifi: [{ family: 'IPv4', internal: false, address: '192.168.1.20' }]
  };

  assert.equal(localIpAddress(interfaces), '192.168.1.20');
  assert.equal(localIpAddress({}), '127.0.0.1');
});

test('inscription, battement de cœur puis désinscription', async () => {
  const server = fakeEureka();
  const registration = register(server);

  await registration.beat();
  await registration.stop();

  assert.deepEqual(server.calls.map(c => c.method), ['POST', 'PUT', 'DELETE']);
  assert.equal(server.calls[0].url, 'http://localhost:8761/eureka/apps/JOB-NOTIFICATION-SERVICE');
  assert.equal(JSON.parse(server.calls[0].body).instance.status, 'UP');
  assert.equal(server.calls[1].url, 'http://localhost:8761/eureka/apps/JOB-NOTIFICATION-SERVICE/job-notification-service:8088');
});

test('après un redémarrage d\'Eureka, le service se réinscrit', async () => {
  const server = fakeEureka();
  const registration = register(server);
  await registration.beat();

  server.knows = false;
  await registration.beat();

  assert.deepEqual(server.calls.map(c => c.method), ['POST', 'PUT', 'PUT', 'POST']);
  await registration.stop();
});

test('Eureka arrêté : le service continue et s\'inscrit quand il revient', async () => {
  const server = fakeEureka();
  server.up = false;
  const registration = register(server);
  await registration.beat();
  assert.equal(server.calls.length, 0);

  server.up = true;
  await registration.beat();

  assert.deepEqual(server.calls.map(c => c.method), ['POST']);
  await registration.stop();
});

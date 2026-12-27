// Inscription auprès d'Eureka par son API REST : l'équivalent, en Node.js, du client Eureka de Spring.
// Au démarrage on s'inscrit, puis un « battement de cœur » régulier signale que le service est toujours là.

import { networkInterfaces } from 'node:os';

const APP = 'JOB-NOTIFICATION-SERVICE';

export function localIpAddress(interfaces = networkInterfaces()) {
  const address = Object.values(interfaces).flat().find(i => i && i.family === 'IPv4' && !i.internal);
  return address?.address ?? '127.0.0.1';
}

function withoutTrailingSlashes(url) {
  let end = url.length;
  while (end > 0 && url[end - 1] === '/') {
    end--;
  }
  return url.slice(0, end);
}

export function buildInstance({ port, ipAddress }) {
  const baseUrl = `http://${ipAddress}:${port}`;
  return {
    instanceId: `job-notification-service:${port}`,
    app: APP,
    hostName: ipAddress,
    ipAddr: ipAddress,
    status: 'UP',
    port: { $: port, '@enabled': 'true' },
    securePort: { $: 443, '@enabled': 'false' },
    vipAddress: 'job-notification-service',
    secureVipAddress: 'job-notification-service',
    homePageUrl: `${baseUrl}/`,
    statusPageUrl: `${baseUrl}/health`,
    healthCheckUrl: `${baseUrl}/health`,
    dataCenterInfo: { '@class': 'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo', name: 'MyOwn' },
    leaseInfo: { renewalIntervalInSecs: 10, durationInSecs: 30 }
  };
}

/**
 * Maintient l'inscription tant que le service tourne. Eureka indisponible n'empêche rien : on réessaie au
 * battement suivant. Renvoie { beat, stop } (beat est exposé pour les tests).
 */
export function startEurekaRegistration({ url, port, ipAddress = localIpAddress(), intervalMs = 10_000,
  fetchFn = fetch, logger = console }) {
  const instance = buildInstance({ port, ipAddress });
  const appUrl = `${withoutTrailingSlashes(url)}/apps/${APP}`;
  const instanceUrl = `${appUrl}/${instance.instanceId}`;
  let registered = false;
  let warned = false;
  let stopped = false;
  let pending = Promise.resolve();

  const call = (target, options) => fetchFn(target, { ...options, signal: AbortSignal.timeout(5000) });

  async function register() {
    const response = await call(appUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ instance })
    });
    if (!response.ok) {
      throw new Error(`inscription refusée (HTTP ${response.status})`);
    }
    registered = true;
    warned = false;
    logger.info(`[eureka] inscrit sous ${APP} (${instance.instanceId})`);
  }

  async function runBeat() {
    try {
      if (registered) {
        const response = await call(instanceUrl, { method: 'PUT' });
        if (response.ok) {
          return;
        }
        // 404 : Eureka a redémarré ou a oublié l'instance, on se réinscrit.
        registered = false;
      }
      await register();
    } catch (err) {
      registered = false;
      if (!warned) {
        logger.warn(`[eureka] serveur injoignable (${err.message}) : nouvel essai en arrière-plan`);
        warned = true;
      }
    }
  }

  function beat() {
    if (!stopped) {
      pending = pending.then(runBeat);
    }
    return pending;
  }

  void beat(); // runBeat gère elle-même ses erreurs
  const timer = setInterval(beat, intervalMs);
  timer.unref?.();

  return {
    beat,
    async stop() {
      stopped = true;
      clearInterval(timer);
      await pending;
      if (!registered) {
        return;
      }
      try {
        await call(instanceUrl, { method: 'DELETE' });
        registered = false;
      } catch (err) {
        logger.warn(`[eureka] désinscription impossible : ${err.message}`);
      }
    }
  };
}

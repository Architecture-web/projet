#!/usr/bin/env python3
"""Teste les communications entre microservices, l'application étant démarrée (./start-all.sh).

  python3 tests/test_communications.py            REST (synchrone) et RabbitMQ (asynchrone)
  python3 tests/test_communications.py --pannes   arrête aussi RabbitMQ un moment, puis vérifie le rattrapage
"""
import base64
import json
import os
import pathlib
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid

AUTH, GAMIF, JOBS = 'http://localhost:8081', 'http://localhost:8084', 'http://localhost:8085'
NOTIF, JOB_NOTIF, MAIL = 'http://localhost:8087', 'http://localhost:8088', 'http://localhost:8025'
COURSE, SANDBOX = 'http://localhost:8082', 'http://localhost:8083'
COMMUNITY, MENTORSHIP = 'http://localhost:8086', 'http://localhost:8089'
GATEWAY = 'http://localhost:8080'
RABBIT = f"http://localhost:{os.environ.get('RABBITMQ_UI_PORT', '15672')}/api"
RABBIT_AUTH = {'Authorization': 'Basic ' + base64.b64encode(b'guest:guest').decode()}


def internal_key():
    """La même clé que les services : variable d'environnement, fichier .env, sinon valeur de développement."""
    env_file = pathlib.Path(__file__).resolve().parent.parent / '.env'
    found = re.search(r'^INTERNAL_API_KEY=(.+)$', env_file.read_text(), re.M) if env_file.exists() else None
    return os.environ.get('INTERNAL_API_KEY') or (found.group(1).strip(' \'"') if found else 'skillquest-dev-internal-key')


INTERNAL = {'X-Internal-Key': internal_key()}
PASSWORD = 'MotDePasse1!'
results = []


def call(method, url, body=None, token=None, headers=None):
    all_headers = {'Content-Type': 'application/json', **(headers or {})}
    if token:
        all_headers['Authorization'] = 'Bearer ' + token
    request = urllib.request.Request(url, method=method, headers=all_headers,
                                     data=None if body is None else json.dumps(body).encode())
    try:
        with urllib.request.urlopen(request, timeout=15) as response:
            status, data = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, data = error.code, error.read()
    try:
        return status, json.loads(data)
    except ValueError:
        return status, data


def check(name, ok, detail=''):
    results.append(bool(ok))
    print('OK   ' if ok else 'ECHEC', name, '' if ok else f'-> {detail}')


def wait(condition, seconds=15):
    end = time.time() + seconds
    while time.time() < end:
        value = condition()
        if value:
            return value
        time.sleep(0.3)
    return None


def mail_texts(address):
    _, found = call('GET', f'{MAIL}/api/v1/search?query=to:{address}')
    return [call('GET', f"{MAIL}/api/v1/message/{m['ID']}")[1] for m in found['messages']]


def register():
    address = f'com{uuid.uuid4().hex[:10]}@demo.tn'
    status, account = call('POST', AUTH + '/api/auth/register',
                           {'email': address, 'password': PASSWORD, 'firstName': 'Lina', 'lastName': 'Test'})
    if status != 201:
        raise SystemExit(f'Inscription impossible : {status} {account}')
    return address, account['userId']


def verify(address):
    def code():
        for mail in mail_texts(address):
            found = re.search(r'\b(\d{6})\b', mail['Text'])
            if found:
                return found.group(1)
        return None
    return call('POST', AUTH + '/api/auth/verify-email', {'email': address, 'code': wait(code)})[1]


def login(address):
    return call('POST', AUTH + '/api/auth/login', {'email': address, 'password': PASSWORD})


def rabbit(method, path, body=None):
    return call(method, RABBIT + path, body, headers=RABBIT_AUTH)


def spy(routing_key):
    """File temporaire qui reçoit une copie des messages de cette clé."""
    name = 'test.' + uuid.uuid4().hex
    rabbit('PUT', f'/queues/%2F/{name}', {'durable': False, 'arguments': {'x-expires': 120000}})
    rabbit('POST', f'/bindings/%2F/e/skillquest.events/q/{name}', {'routing_key': routing_key})
    return name


def read(queue):
    def get():
        _, messages = rabbit('POST', f'/queues/%2F/{queue}/get',
                             {'count': 1, 'ackmode': 'ack_requeue_false', 'encoding': 'auto'})
        return messages if isinstance(messages, list) else None
    messages = wait(get, 60)
    return json.loads(messages[0]['payload']) if messages else {}


def publish(routing_key, payload):
    rabbit('POST', '/exchanges/%2F/skillquest.events/publish',
           {'routing_key': routing_key, 'properties': {'content_type': 'application/json'},
            'payload': payload if isinstance(payload, str) else json.dumps(payload), 'payload_encoding': 'string'})


def profile_exists(user_id):
    return call('GET', f'{GAMIF}/api/gamification/profiles/{user_id}')[0] == 200


def welcomed(token):
    _, items = call('GET', NOTIF + '/api/notifications', token=token)
    return [i for i in items if i['type'] == 'WELCOME'] if isinstance(items, list) else []


def test_sync_and_registration():
    print('\n-- Synchrone (REST) et inscription')
    queue = spy('auth.user.registered')
    address, user_id = register()
    check("auth -> gamification : profil joueur créé à l'inscription", wait(lambda: profile_exists(user_id)))
    url = f'{AUTH}/api/auth/users/{user_id}/summary'
    status, summary = call('GET', url, headers=INTERNAL)
    check('service -> auth : résumé avec la clé interne', status == 200 and summary['email'] == address, status)
    status, _ = call('GET', url)
    check('résumé refusé sans identité (401)', status == 401, status)

    print('\n-- Asynchrone (RabbitMQ)')
    event = read(queue)
    check('auth publie auth.user.registered', event.get('userId') == user_id and event.get('email') == address, event)
    session = verify(address)
    check("notification-service consomme l'inscription : historique",
          wait(lambda: len(welcomed(session['accessToken'])) == 1))
    check('notification-service envoie le message de bienvenue',
          wait(lambda: any('Bienvenue' in m['Subject'] for m in mail_texts(address))))
    publish('auth.user.registered', event)
    time.sleep(2)
    check('événement reçu deux fois : une seule notification', len(welcomed(session['accessToken'])) == 1)
    return address, user_id, session


def test_logout(session):
    token = session['accessToken']
    urls = [GAMIF + '/api/quizzes', JOBS + '/api/jobs/applications/mine', NOTIF + '/api/notifications',
            JOB_NOTIF + '/api/notifications', COURSE + '/api/courses/enrollments/me', SANDBOX + '/api/submissions']
    before = [call('GET', url, token=token)[0] for url in urls]
    check('jeton accepté par les 6 services avant la déconnexion', before == [200] * 6, before)
    call('POST', AUTH + '/api/auth/logout', {'refreshToken': session['refreshToken']}, token)
    refused = wait(lambda: [call('GET', url, token=token)[0] for url in urls] == [401] * 6, 5)
    check('auth.token.revoked : jeton refusé par les 6 services après la déconnexion', refused,
          [call('GET', url, token=token)[0] for url in urls])


def test_gateway(token):
    print('\n-- API Gateway')
    _, running = call('GET', GATEWAY + '/api/services')
    expected = {'auth-service', 'gamification-service', 'job-board-service', 'notification-service', 'job-notification-service',
                'course-service', 'code-execution-service', 'community-service', 'mentorship-service'}
    check('Eureka connaît les 9 services', expected <= set(running), running)
    check("page d'accueil servie par la gateway", call('GET', GATEWAY + '/index.html')[0] == 200)
    paths = ['/api/quizzes', '/api/jobs/applications/mine', '/api/notifications', '/api/job-notifications',
             '/api/courses/enrollments/me', '/api/submissions']
    got = [call('GET', GATEWAY + path, token=token)[0] for path in paths]
    check('les 6 services répondent à travers la gateway', got == [200] * 6, got)
    got = [call('GET', GATEWAY + path)[0] for path in paths]
    check('sans jeton : refusé (401)', got == [401] * 6, got)
    got = [call('POST', GATEWAY + path, {}, token, INTERNAL)[0]
           for path in ('/api/notifications/direct-email', '/api/gamification/profiles')]
    check('routes internes fermées (403), même avec la clé interne', got == [403] * 2, got)
    user_id = json.loads(base64.urlsafe_b64decode(token.split('.')[1] + '=='))['sub']
    status, _ = call('GET', f'{GATEWAY}/api/auth/users/{user_id}/summary', headers=INTERNAL)
    check("la clé interne d'un client externe est ignorée", status == 401, status)


def test_abuse(address, user_id):
    def report(reporter):
        publish('community.user.reported', {'eventId': uuid.uuid4().hex, 'eventType': 'USER_REPORTED_ABUSE',
                                            'targetUserId': user_id, 'reporterId': reporter, 'reason': 'Spam'})
    for _ in range(4):
        report('meme-personne')
    time.sleep(2)
    check('4 signalements de la même personne : compte toujours actif', login(address)[0] == 200)
    report('deuxieme')
    report('troisieme')
    check('3 personnes différentes : compte suspendu', wait(lambda: login(address)[0] == 403))

    def dead():
        return rabbit('GET', '/queues/%2F/auth.dead-letter.queue')[1].get('messages', 0)
    before = dead()
    publish('community.user.reported', 'pas du json')
    check("message illisible : déplacé dans la file d'erreurs", wait(lambda: dead() > before, 20))


def test_community_and_mentorship(token):
    print('\n-- Community <-> Mentorship (REST Synchrone & RabbitMQ Asynchrone)')
    status, threads = call('GET', GATEWAY + '/api/community/threads')
    check('gateway -> community-service : liste des fils publique (200)', status == 200 and isinstance(threads, list), status)
    status, stats = call('GET', GATEWAY + '/api/community/users/1029ab42-1111-2222-3333-000000000002/stats')
    check('community-service expose les stats pour mentorship-service', status == 200 and 'reputationScore' in stats, status)
    status, mentors = call('GET', GATEWAY + '/api/mentorship/mentors')
    check('gateway -> mentorship-service : liste des mentors publique (200)', status == 200 and isinstance(mentors, list), status)
    status, _ = call('GET', GATEWAY + '/api/community/admin/overview', token=token)
    check('community admin refusé pour ROLE_STUDENT (403)', status == 403, status)
    status, _ = call('GET', GATEWAY + '/api/mentorship/admin/overview', token=token)
    check('mentorship admin refusé pour ROLE_STUDENT (403)', status == 403, status)


def test_broker_outage():
    print('\n-- Panne de RabbitMQ')
    subprocess.run(['docker', 'compose', 'stop', 'rabbitmq'], check=True, capture_output=True)
    try:
        address, user_id = register()
        check('inscription possible sans RabbitMQ', True)
        session = verify(address)
        check('profil joueur créé malgré la panne', wait(lambda: profile_exists(user_id)))
    finally:
        subprocess.run(['docker', 'compose', 'up', '-d', '--wait', 'rabbitmq'], check=True, capture_output=True)
    check("au retour de RabbitMQ, l'événement en attente est envoyé et traité",
          wait(lambda: welcomed(session['accessToken']), 90))


if __name__ == '__main__':
    account, account_id, tokens = test_sync_and_registration()
    test_gateway(tokens['accessToken'])
    test_community_and_mentorship(tokens['accessToken'])
    test_logout(tokens)
    test_abuse(account, account_id)
    if '--pannes' in sys.argv:
        test_broker_outage()
    print(f'\n{sum(results)}/{len(results)} vérifications réussies')
    sys.exit(0 if all(results) else 1)

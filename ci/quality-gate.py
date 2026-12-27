#!/usr/bin/env python3
"""Crée ou met à jour le Quality Gate « SkillQuest » de SonarQube et le définit par défaut.

Lancé par start-ci.sh. Après une modification des seuils : python3 ci/quality-gate.py
Ce fichier fait foi : une condition ajoutée à la main dans SonarQube est supprimée.
"""
import base64
import json
import os
import pathlib
import sys
import urllib.error
import urllib.parse
import urllib.request

SONAR = "http://localhost:9000"
GATE = "SkillQuest"

# (métrique, opérateur, seuil) : le Quality Gate est REFUSÉ si « valeur opérateur seuil » est vrai.
# LT = inférieur à, GT = supérieur à. Notes : 1 = A ... 5 = E.
CONDITIONS = [
    # Nouveau code : exigeant
    ("new_violations", "GT", "0"),                  # aucun nouveau problème
    ("new_coverage", "LT", "80"),                   # au moins 80 % testé
    ("new_duplicated_lines_density", "GT", "3"),    # au plus 3 % dupliqué
    ("new_security_hotspots_reviewed", "LT", "100"),  # points sensibles tous vérifiés
    # Tout le code : empêche le projet de régresser
    ("coverage", "LT", "70"),
    ("duplicated_lines_density", "GT", "6"),
    ("software_quality_maintainability_rating", "GT", "1"),  # note A obligatoire
    # 4 problèmes bloquants existent en Java : baisser ce seuil à chaque correction, jusqu'à 0
    ("software_quality_blocker_issues", "GT", "4"),
]


def password():
    if os.environ.get("SONAR_ADMIN_PASSWORD"):
        return os.environ["SONAR_ADMIN_PASSWORD"]
    env = pathlib.Path(__file__).with_name(".env")
    if env.exists():
        for line in env.read_text().splitlines():
            if line.startswith("SONAR_ADMIN_PASSWORD="):
                return line.split("=", 1)[1]
    sys.exit("SONAR_ADMIN_PASSWORD introuvable : lancer d'abord ./ci/start-ci.sh")


AUTH = "Basic " + base64.b64encode(f"admin:{password()}".encode()).decode()


def api(action, post=False, **params):
    url, data = f"{SONAR}/api/qualitygates/{action}", urllib.parse.urlencode(params)
    if not post:
        url += f"?{data}"
    request = urllib.request.Request(url, data=data.encode() if post else None, headers={"Authorization": AUTH})
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            body = response.read()
    except urllib.error.HTTPError as error:
        sys.exit(f"SonarQube refuse {action} {params} : {error.code} {error.read().decode()}")
    except urllib.error.URLError as error:
        sys.exit(f"SonarQube injoignable sur {SONAR} : {error.reason}")
    return json.loads(body) if body else {}


if GATE not in [gate["name"] for gate in api("list")["qualitygates"]]:
    api("create", post=True, name=GATE)

existing = {c["metric"]: c for c in api("show", name=GATE).get("conditions", [])}
for metric, op, error in CONDITIONS:
    current = existing.pop(metric, None)
    if current is None:
        api("create_condition", post=True, gateName=GATE, metric=metric, op=op, error=error)
    elif (current["op"], current["error"]) != (op, error):
        api("update_condition", post=True, id=current["id"], metric=metric, op=op, error=error)
for condition in existing.values():
    api("delete_condition", post=True, id=condition["id"])

api("set_as_default", post=True, name=GATE)
print(f"Quality Gate « {GATE} » : {len(CONDITIONS)} conditions, utilisé par défaut")
